package com.devscafe.citymustgrow.client.map;

import java.util.List;
import java.util.Map;

/**
 * The little pictures of the kingdom's map, drawn pixel by pixel from rows of characters so they
 * stay crisp at any GUI scale and need no texture: {@code #} the outline, {@code o} the marker's
 * colour, {@code w} white, {@code k} dark wood, {@code .} nothing. A {@linkplain #token() token} is
 * a white glyph on a round seal of the marker's colour, the way missions are drawn, so it reads on
 * any land.
 */
public enum MarkerIcon {
    LAND(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            ".#o#oo#",
            "#o#wo#o",
            "#ooooo#",
            "#######"),
    VILLAGE(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            "#ooooo#",
            ".#www#.",
            ".#wkw#.",
            ".#####."),
    CAPITAL(false,
            "#.#.#.#",
            "#o#o#o#",
            "#ooooo#",
            "#owwwo#",
            "#owkwo#",
            "#owkwo#",
            "#######"),
    ROAD(false,
            "##...##",
            "#o#.#o#",
            ".#o#o#.",
            "..#o#..",
            ".#o#o#.",
            "#o#.#o#",
            "##...##"),
    BANNER(false,
            "##.....",
            "#o####.",
            "#ooooo#",
            "#ooooo#",
            "#o####.",
            "#......",
            "#......"),
    CARAVAN(false,
            ".......",
            "#####..",
            "#ooo##.",
            "#ooooo#",
            "#######",
            "#w#.#w#",
            ".#...#."),
    PARTY(false,
            "#######",
            "#ooooo#",
            "#owwwo#",
            "#ooooo#",
            ".#ooo#.",
            "..#o#..",
            "...#..."),
    PLAYER(false,
            "..###..",
            ".#ooo#.",
            "#ooooo#",
            "#oowoo#",
            "#ooooo#",
            ".#ooo#.",
            "..###.."),
    MARK(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            "#oowoo#",
            ".#ooo#.",
            "..#o#..",
            "...#..."),
    FLAG(false,
            "#####..",
            "#ooo#..",
            "#ooo##.",
            "#oooo#.",
            "#####..",
            "#......",
            "#......"),
    BED(false,
            ".......",
            "##.....",
            "#w#####",
            "#wooooo",
            "#######",
            "#.....#",
            "......."),
    DEATH(false,
            "#.....#",
            ".#...#.",
            "..#.#..",
            "...#...",
            "..#.#..",
            ".#...#.",
            "#.....#"),
    QUEST(true,
            "..w..",
            "..w..",
            "..w..",
            ".....",
            "..w.."),
    RIVALS(true,
            "w...w",
            ".w.w.",
            "..w..",
            ".w.w.",
            "w...w"),
    RUMOUR(true,
            "wwwww",
            "wwwww",
            "wwwww",
            ".ww..",
            ".w..."),
    TARGET(true,
            "..w..",
            ".www.",
            "..w..",
            ".www.",
            ".w.w."),
    SETTLE(true,
            "....w",
            "...ww",
            "w.ww.",
            "www..",
            ".w..."),
    /** A tankard with its head of foam: a tavern (decision tavernas-e-mercenarios). */
    TANKARD(false,
            "#####..",
            "#www###",
            "#ooo#.#",
            "#ooo#.#",
            "#ooo###",
            "#ooo#..",
            "#####.."),
    /** A shack with a fire at its door: a bandits' hideout (decision bandidos-e-desvantagem). */
    HIDEOUT(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            "#ooooo#",
            ".#k#k#.",
            ".#k#k#.",
            ".#####."),
    /** Two crossed blades: a band of bandits. */
    BANDITS(true,
            "w...w",
            "ww.ww",
            ".www.",
            "ww.ww",
            "w...w"),
    /** The village's bell: its center (decision mapa-do-reino, places of a village). */
    BELL(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            ".#ooo#.",
            "#ooooo#",
            "#######",
            "...#..."),
    /** A hall with columns: the village's seat, where it stands apart from the bell. */
    HALL(false,
            "...#...",
            "..#o#..",
            ".#ooo#.",
            "#######",
            "#w#w#w#",
            "#w#w#w#",
            "#######"),
    /** A crenellated tower: a guard post, a watchtower, a garrison. */
    TOWER(false,
            "#.#.#.#",
            "#######",
            ".#ooo#.",
            ".#oko#.",
            ".#ooo#.",
            ".#ooo#.",
            ".#####."),
    /** A cross: a chapel, a church, a cathedral. */
    CROSS(false,
            "..###..",
            "..#o#..",
            "###o###",
            "#ooooo#",
            "###o###",
            "..#o#..",
            "..###.."),
    /** A stall under a striped awning: the market. */
    STALL(false,
            "#######",
            "#owowo#",
            "#######",
            ".#...#.",
            ".#...#.",
            "#######",
            "#ooooo#"),
    /** A well under its little roof, water in it. */
    WELL(false,
            "..###..",
            ".#kkk#.",
            "#######",
            ".#...#.",
            "#######",
            "#ooooo#",
            "#######"),
    /** A crate: the storehouse. */
    CRATE(false,
            "#######",
            "##ooo##",
            "#o#o#o#",
            "#oo#oo#",
            "#o#o#o#",
            "##ooo##",
            "#######"),
    /** An anvil: the forge. */
    ANVIL(false,
            ".......",
            "#######",
            "#ooooo#",
            ".##o##.",
            "..#o#..",
            ".#ooo#.",
            "#######");

    /** The side of a seal, glyph and border. */
    public static final int TOKEN = 9;
    private static final int OUTLINE = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WOOD = 0xFF3A2A18;
    private static final Map<Character, Integer> FIXED = Map.of('#', OUTLINE, 'w', WHITE, 'k', WOOD);
    /** A round seal: outline and colour. */
    private static final List<String> SEAL = List.of(
            "..#####..",
            ".#ooooo#.",
            "#ooooooo#",
            "#ooooooo#",
            "#ooooooo#",
            "#ooooooo#",
            "#ooooooo#",
            ".#ooooo#.",
            "..#####..");

    private final boolean token;
    private final List<String> rows;

    MarkerIcon(boolean token, String... rows) {
        this.token = token;
        this.rows = List.of(rows);
    }

    public boolean token() {
        return token;
    }

    /** Its rows of characters. */
    public List<String> rows() {
        return rows;
    }

    /** How wide and tall it is drawn, seal included. */
    public int side() {
        return token ? TOKEN : rows.size();
    }

    /** Draws it centered on ({@code cx}, {@code cy}) in {@code colour} (ARGB). */
    public void draw(PixelSink sink, int cx, int cy, int colour) {
        int left = cx - side() / 2;
        int top = cy - side() / 2;
        if (token) {
            paint(sink, SEAL, left, top, colour);
            paint(sink, rows, left + 2, top + 2, colour);
        } else {
            paint(sink, rows, left, top, colour);
        }
    }

    private static void paint(PixelSink sink, List<String> rows, int left, int top, int colour) {
        var palette = new java.util.HashMap<>(FIXED);
        palette.put('o', colour);
        for (int y = 0; y < rows.size(); y++) {
            var row = rows.get(y);
            for (int x = 0; x < row.length(); x++) {
                var argb = palette.get(row.charAt(x));
                if (argb != null) {
                    sink.fill(left + x, top + y, 1, 1, argb);
                }
            }
        }
    }
}
