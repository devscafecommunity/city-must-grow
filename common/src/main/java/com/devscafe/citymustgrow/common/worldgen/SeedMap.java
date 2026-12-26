package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.core.village.Isolation;
import com.devscafe.citymustgrow.core.village.SiteSurvey;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The plan of a region's villages drawn from the seed alone (playtest 2026-12-22: seeing the plan
 * without walking the world): the land as the noise sketches it (water, height, a tint by biome),
 * the site each start's survey chose (a disc, larger and warmer the higher the level) or why a
 * start in a village's biome has none (a red cross and the reason's first letter; faint where the
 * game itself starts no village),
 * a line from each village to its nearest neighbour, and each capital ringed in gold with lines to
 * the two villages nearest it, the allies a kingdom asks. Nothing is generated or loaded.
 */
public final class SeedMap {

    /** Samples of land along a side of the map. */
    static final int SAMPLES = 200;
    /** Pixels a sample is drawn as. */
    static final int SCALE = 4;
    /** Letters of the legend to a line. */
    private static final int LEGEND_WIDTH = 125;
    /** The allies a capital is drawn with. */
    static final int ALLIES = GrownVillage.CAPITAL_ALLIES;

    private static final Color[] LEVELS = {new Color(0xFFFFFF), new Color(0xFFF176), new Color(0xFFB74D), new Color(0xFF7043),
        new Color(0xE53935), new Color(0x8E24AA)};
    private static final Color GOLD = new Color(0xFFD700);

    private SeedMap() {
    }

    /** One village of the map. */
    public record Mark(ChunkPos start, VillageSites.Site site, int level, Isolation isolation) {
    }

    /** The map, what it counts, and what reading it cost. */
    public record Drawn(BufferedImage image, String summary, List<Mark> villages) {
    }

    /** The map of the {@code radius} blocks round {@code centre} of the world of {@code seed}. */
    public static Drawn draw(VillageStructure village, RegistryAccess registries, long seed, ChunkPos centre, int radius,
                             ChunkGenerator generator, RandomState random, net.minecraft.world.level.LevelHeightAccessor height) {
        int midX = centre.getMiddleBlockX();
        int midZ = centre.getMiddleBlockZ();
        int step = Math.max(1, Math.ceilDiv(2 * radius, SAMPLES));
        int side = 2 * radius / step;
        var image = new BufferedImage(side * SCALE, side * SCALE, BufferedImage.TYPE_INT_RGB);
        int sea = generator.getSeaLevel();
        long began = System.nanoTime();
        for (int row = 0; row < side; row++) {
            for (int column = 0; column < side; column++) {
                int x = midX - radius + column * step;
                int z = midZ - radius + row * step;
                var land = NoiseTerrain.sketch(generator, random, height, x, z);
                var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(Math.max(sea, land.groundY())),
                        QuartPos.fromBlock(z), random.sampler());
                int colour = colour(land.groundY(), sea, biome.unwrapKey().map(key -> key.identifier().getPath()).orElse(""));
                for (int py = 0; py < SCALE; py++) {
                    for (int px = 0; px < SCALE; px++) {
                        image.setRGB(column * SCALE + px, row * SCALE + py, colour);
                    }
                }
            }
        }
        long sketched = System.nanoTime();
        var placement = VillageNeighbours.of(registries, village).orElseThrow();
        var cells = VillageNeighbours.cells(placement, seed, centre, radius, generator, random, height);
        var marks = new ArrayList<Mark>();
        var refused = new TreeMap<String, Integer>();
        var byLevel = new TreeMap<Integer, Integer>();
        var pen = image.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        double scale = (double) SCALE / step;
        for (var cell : cells) {
            int sx = (int) ((cell.start().getMiddleBlockX() - midX + radius) * scale);
            int sz = (int) ((cell.start().getMiddleBlockZ() - midZ + radius) * scale);
            if (cell.survey().site().isEmpty()) {
                var why = cell.survey().refusal().name().toLowerCase(Locale.ROOT);
                refused.merge(why, 1, Integer::sum);
                if (!cell.survey().biome()) {
                    // Where the game itself starts no village (sea, forest, mountains): a faint mark, they are most of the map.
                    pen.setColor(new Color(0, 0, 0, 90));
                    pen.setStroke(new BasicStroke(1));
                    pen.drawLine(sx - 2, sz - 2, sx + 2, sz + 2);
                    pen.drawLine(sx - 2, sz + 2, sx + 2, sz - 2);
                    continue;
                }
                pen.setColor(new Color(0xD50000));
                pen.setStroke(new BasicStroke(2));
                pen.drawLine(sx - 5, sz - 5, sx + 5, sz + 5);
                pen.drawLine(sx - 5, sz + 5, sx + 5, sz - 5);
                pen.drawString(why.substring(0, 1).toUpperCase(Locale.ROOT), sx + 7, sz + 4);
                continue;
            }
            int level = village.levelAt(registries, seed, cell.start(), generator, random, height);
            var isolation = village.isolation(registries, seed, cell.start(), generator, random, height).orElseThrow();
            marks.add(new Mark(cell.start(), cell.survey().site().orElseThrow(), level, isolation));
            byLevel.merge(level, 1, Integer::sum);
        }
        long planned = System.nanoTime();
        for (var mark : marks) {
            var others = marks.stream().filter(other -> other != mark)
                    .sorted(Comparator.comparingLong(other -> squared(other.site(), mark.site()))).toList();
            int x = (int) ((mark.site().x() - midX + radius) * scale);
            int z = (int) ((mark.site().z() - midZ + radius) * scale);
            boolean capital = mark.level() >= VillageLevel.CAPITAL;
            for (int i = 0; i < Math.min(others.size(), capital ? ALLIES : 1); i++) {
                int ox = (int) ((others.get(i).site().x() - midX + radius) * scale);
                int oz = (int) ((others.get(i).site().z() - midZ + radius) * scale);
                pen.setColor(capital ? GOLD : new Color(255, 255, 255, 110));
                pen.setStroke(capital ? new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] {6, 4}, 0)
                        : new BasicStroke(1));
                pen.drawLine(x, z, ox, oz);
            }
        }
        for (var mark : marks) {
            int x = (int) ((mark.site().x() - midX + radius) * scale);
            int z = (int) ((mark.site().z() - midZ + radius) * scale);
            int size = 3 + mark.level();
            pen.setColor(LEVELS[mark.level() - 1]);
            pen.fillOval(x - size, z - size, 2 * size, 2 * size);
            pen.setColor(Color.BLACK);
            pen.setStroke(new BasicStroke(1));
            pen.drawOval(x - size, z - size, 2 * size, 2 * size);
            if (mark.level() >= VillageLevel.CAPITAL) {
                pen.setColor(GOLD);
                pen.setStroke(new BasicStroke(2));
                pen.drawOval(x - size - 3, z - size - 3, 2 * size + 6, 2 * size + 6);
            }
            pen.setColor(Color.BLACK);
            pen.drawString(Integer.toString(mark.level()), x - 3, z + 4);
        }
        var summary = ("%d starts, %d villages, %d with no site %s; by level %s; %d blocks a sample; land sketched in %.0f ms, "
                + "villages planned in %.0f ms").formatted(cells.size(), marks.size(), cells.size() - marks.size(), refused, byLevel, step,
                (sketched - began) / 1e6, (planned - sketched) / 1e6);
        legend(pen, summary, seed, midX, midZ, radius);
        pen.dispose();
        return new Drawn(image, summary, List.copyOf(marks));
    }

    private static void legend(java.awt.Graphics2D pen, String summary, long seed, int x, int z, int radius) {
        var lines = new ArrayList<String>();
        lines.add("seed %d, %d blocks round %d %d (north up; from %d %d to %d %d)".formatted(seed, radius, x, z, x - radius, z - radius,
                x + radius, z + radius));
        for (int from = 0; from < summary.length(); from += LEGEND_WIDTH) {
            lines.add(summary.substring(from, Math.min(summary.length(), from + LEGEND_WIDTH)));
        }
        lines.add("disc = village, at its surveyed site (number and colour: level 1-6); white line = its nearest neighbour;");
        lines.add("gold ring and dashes = a capital and the two villages nearest it; red X = a start in a village's biome with no");
        lines.add("site (W water, B below sea, S steep, N no land); faint x = a start where the game starts no village (biome)");
        pen.setColor(new Color(0, 0, 0, 185));
        pen.fillRect(0, 0, 800, 14 * lines.size() + 6);
        pen.setColor(Color.WHITE);
        for (int i = 0; i < lines.size(); i++) {
            pen.drawString(lines.get(i), 4, 14 * (i + 1));
        }
    }

    private static long squared(VillageSites.Site one, VillageSites.Site other) {
        long dx = (long) one.x() - other.x();
        long dz = (long) one.z() - other.z();
        return dx * dx + dz * dz;
    }

    /** The colour of a sample: water darker the deeper, land lighter the higher, tinted by its biome. */
    static int colour(int top, int sea, String biome) {
        if (top < sea - 1) {
            int depth = Math.clamp(sea - top, 0, 40);
            return new Color(30, 70 + (40 - depth) * 2, 140 + (40 - depth) * 2).getRGB();
        }
        int[] tint = biome.contains("desert") || biome.contains("badlands") || biome.contains("beach") ? new int[] {214, 200, 140}
                : biome.contains("snow") || biome.contains("frozen") || biome.contains("ice") || biome.contains("grove") ? new int[] {225, 232, 236}
                : biome.contains("savanna") ? new int[] {160, 160, 80}
                : biome.contains("taiga") ? new int[] {70, 110, 85}
                : biome.contains("forest") || biome.contains("jungle") || biome.contains("swamp") ? new int[] {60, 120, 60}
                : biome.contains("peaks") || biome.contains("stony") || biome.contains("hills") ? new int[] {140, 140, 140}
                : new int[] {120, 175, 90};
        double shade = 0.75 + Math.clamp(top - sea, 0, 100) / 200.0;
        return new Color((int) Math.min(255, tint[0] * shade), (int) Math.min(255, tint[1] * shade), (int) Math.min(255, tint[2] * shade))
                .getRGB();
    }
}
