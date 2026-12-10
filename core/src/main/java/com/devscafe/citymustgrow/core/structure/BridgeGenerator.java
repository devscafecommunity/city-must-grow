package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * A bridge over a river, where a road the village lays meets water. The recipe's width is the span
 * along the crossing, banks included; its depth is the bridge's breadth, parapets or rails
 * included; its {@code floors} are the bridge's grade, as the village's level affords it:
 *
 * <ol>
 *   <li>a timber trestle: bents of log posts standing on the bed at an even beat, a cap beam across
 *       each, stringers along the sides, a deck of planks, a rail along each edge with a post over
 *       every bent and a lantern on every other one;</li>
 *   <li>a stone bridge of round arches, an odd number when it can, spans alike: piers with a pointed
 *       cutwater upstream and down, the arch rings in dressed stone with corbelled haunches, the
 *       spandrels of rough stone gone mossy at the waterline, a corbelled cornice under the
 *       parapets, a lantern on a pillar over each pier;</li>
 *   <li>a grand bridge: several half-round arches, the middle one the widest, the piers carried up as
 *       buttresses into refuges that open off the walk, a lamp post in each refuge's parapet, and,
 *       where the banks give room, a roofed gateway at each end.</li>
 * </ol>
 *
 * <p>Its levels are the river's, not the land's (see {@code docs/decisions/bridge-generator.md}):
 * {@code y = 0} is the layer of the river bed's top block, the water stands {@link #WATER} deep over
 * it and the banks' top block is at {@link #BANK}. The grid never holds water: every cell meant for
 * it, under the arches and between the bents, is {@link Role#OUTSIDE}, left as the river has it. The
 * piers and posts stand on the bed in the bottom layer, as a house's walls stand on its footing:
 * where the real bed lies deeper, they are carried down to it. Under the approaches the bank is
 * {@link Role#GROUND}, made up to its level where it falls short.
 *
 * <p>The crossing runs along x, from the west bank at {@code x = 0} to the east one; the plan's front
 * is {@link Facing#EAST}, the way across. Each end is a landing of paving level with the bank, then
 * a flight of steps up to the deck. The plan has no entrance anchor: an entrance is a door to the
 * {@link VoxelValidator}, and a bridge has none. What the validator's paths check for a house, a way
 * from the land to every bed, is checked here as {@link #crossable}: a villager and a player walk
 * from the bank at one end to the bank at the other, on the deck and the steps alone.
 *
 * <p>Like the house it is decided in steps, each from its own stream: the beat of the bents, the
 * arches' spans and whether there are gateways ({@link Phase#MASSING}), then the weathering of the
 * stone and which pillars carry a lantern ({@link Phase#TRIM}).
 */
public final class BridgeGenerator implements StructureGenerator {

    public static final String TYPE = "bridge";
    public static final int VERSION = 1;
    /** A trestle over a stream a stride wide. */
    public static final int MIN_SIZE = 3;
    public static final int MAX_SIZE = 48;
    /** The grades, as {@link StructureRecipe#floors()} gives them. */
    public static final int TIMBER = 1;
    public static final int STONE = 2;
    public static final int GRAND = 3;
    /** The broadest bridge: a road's three blocks, with room for parapets and refuges. */
    public static final int MAX_BREADTH = 7;
    /** The level of the water's top block over the bed. */
    public static final int WATER = 2;
    /** The level of the banks' top block: one above the water. */
    public static final int BANK = WATER + 1;
    /** The level from which the arches start to close: the piers stand a block clear of the water first. */
    static final int SPRING = BANK;
    /** The timber deck: on stringers two over the bank, so a boat passes under the knee braces. */
    static final int TIMBER_DECK = BANK + 3;
    /** Piers along the crossing; the middle one of an even number of arches may take one more. */
    static final int PIER = 3;
    static final int MIN_OPENING = 3;
    static final int MAX_OPENING = 9;
    /** A stone bridge's arches rise this much at most: the wider ones are segments, flatter than half a circle. */
    static final int STONE_RISE = 3;
    /** How much wider than the others the middle arch (or the two middle ones) of a grand bridge is. */
    static final int CROWN = 2;
    /** The columns a gateway takes at each end of a grand bridge. */
    static final int GATE = 4;
    /** Headroom over the walk under a gateway's lintel. */
    private static final int GATE_HEADROOM = 3;
    /** A post or a pillar stands this tall at the foot of each flight. */
    private static final int NEWEL = 2;

    /**
     * One opening or one pier along the crossing: its first column, how many it takes and, for an
     * arch, how high it rises over its springing.
     */
    record Bay(int from, int width, int rise) {

        int to() {
            return from + width - 1;
        }

        boolean holds(int x) {
            return x >= from && x <= to();
        }
    }

    /**
     * The bridge decided along its length: the grade, the level of the deck, how many columns of
     * each end a gateway takes, and what stands in the river (arches and piers, or the bents of a
     * trestle).
     */
    record Layout(int width, int depth, int grade, int deck, int gate, List<Bay> arches, List<Bay> piers,
                  List<Integer> bents) {

        /** Columns of each end on the bank: the landing, the flight and the abutment the deck rests on. */
        int abutment() {
            return gate + deck - 2;
        }

        /** How far the column is from the nearer end. */
        int end(int x) {
            return Math.min(x, width - 1 - x);
        }

        /** The way up from the nearer bank. */
        Facing up(int x) {
            return x < width / 2 ? Facing.EAST : Facing.WEST;
        }

        /** The level of the block one walks on in column {@code x}: the landing, a step, the deck. */
        int surface(int x) {
            int end = end(x);
            return end <= gate ? BANK : end < abutment() - 1 ? BANK + end - gate : deck;
        }

        boolean onLanding(int x) {
            return end(x) <= gate;
        }

        boolean onStep(int x) {
            return end(x) > gate && end(x) < abutment() - 1;
        }

        boolean onBank(int x) {
            return end(x) < abutment();
        }

        /** The row of the rails or the parapet on the north side; the south one mirrors it. */
        int edge() {
            return grade == GRAND ? 1 : 0;
        }

        boolean walk(int z) {
            return z > edge() && z < depth - 1 - edge();
        }

        boolean edgeRow(int z) {
            return z == edge() || z == depth - 1 - edge();
        }

        /** Rows of the stone body: the arches' barrels, the piers, the spandrels. */
        boolean body(int z) {
            return z > 0 && z < depth - 1;
        }

        /** The facing back into the bridge from row {@code z}. */
        Facing inwards(int z) {
            return z < depth / 2 ? Facing.SOUTH : Facing.NORTH;
        }

        Optional<Bay> pier(int x) {
            return piers.stream().filter(pier -> pier.holds(x)).findFirst();
        }

        int height() {
            int top = deck + GATE_HEADROOM + 1;
            return gate > 0 ? Math.max(top, BANK + GATE_HEADROOM + 4) : top;
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public int version() {
        return VERSION;
    }

    @Override
    public int minSize() {
        return MIN_SIZE;
    }

    @Override
    public int maxSize() {
        return MAX_SIZE;
    }

    /** The narrowest a bridge of this grade is: a grand one keeps a walk of two between its parapets. */
    public static int minBreadth(int grade) {
        return grade == GRAND ? 6 : 3;
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a bridge of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        int grade = recipe.floors();
        if (grade > GRAND || recipe.beds() != 0) {
            return new Outcome.Inviable(Phase.PROGRAM, "a bridge is of grade 1 to " + GRAND + " and sleeps nobody");
        }
        if (recipe.depth() < minBreadth(grade) || recipe.depth() > MAX_BREADTH) {
            return new Outcome.Inviable(Phase.MASSING, "a bridge of grade " + grade + " is " + minBreadth(grade) + " to "
                    + MAX_BREADTH + " broad");
        }
        if (recipe.width() < MIN_SIZE || recipe.width() > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a bridge spans " + MIN_SIZE + " to " + MAX_SIZE);
        }
        var mass = Phase.MASSING.random(recipe.seed());
        // Drawn whatever the grade, so each grade reads the same numbers off the seed.
        int reach = 3 + mass.nextInt(2);
        int target = 5 + 2 * mass.nextInt(2);
        boolean wantsGate = mass.nextInt(3) != 0;
        var layout = switch (grade) {
            case TIMBER -> trestle(recipe.width(), recipe.depth(), reach);
            case STONE -> arched(recipe.width(), recipe.depth(), STONE, target, 0);
            default -> (wantsGate ? arched(recipe.width(), recipe.depth(), GRAND, target, GATE) : Optional.<Layout>empty())
                    .or(() -> arched(recipe.width(), recipe.depth(), GRAND, target, 0));
        };
        if (layout.isEmpty()) {
            return new Outcome.Inviable(Phase.MASSING, "no bridge of grade " + grade + " spans " + recipe.width());
        }
        var grid = voxelise(layout.get(), Phase.TRIM.random(recipe.seed()));
        var anchors = new ArrayList<Anchor>();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.role(x, y, z) == Role.LANTERN) {
                        anchors.add(new Anchor(Anchor.Kind.LIGHT, x, y, z, Facing.NORTH));
                    }
                }
            }
        }
        var plan = new StructurePlan(recipe, grid, Facing.EAST, anchors);
        // Support and wholeness as any structure's; the way across instead of the paths to beds.
        var flaws = VoxelValidator.check(plan, List.of());
        if (!flaws.isEmpty()) {
            return new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
        }
        for (var agent : List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER)) {
            if (!crossable(grid, agent)) {
                return new Outcome.Inviable(Phase.VOXEL, "no way across for the " + agent.name());
            }
        }
        return new Outcome.Built(plan);
    }

    /**
     * A trestle: bents standing at most {@code reach} apart between the abutments, at an even beat
     * and mirrored about the middle (where the crossing has no middle column, there is no bent in it).
     */
    private static Optional<Layout> trestle(int width, int depth, int reach) {
        var layout = new Layout(width, depth, TIMBER, TIMBER_DECK, 0, List.of(), List.of(), List.of());
        int seat = layout.abutment() - 1;
        int length = width - 1 - 2 * seat;
        if (length < 2) {
            return Optional.empty();
        }
        int intervals = (length + reach - 1) / reach;
        if (intervals % 2 == 0 && length % 2 == 1) {
            // An even count would put a bent on the middle of a crossing that has none: one interval
            // more where that still leaves two columns between bents, else one less (a span of five at most).
            intervals += length >= 2 * (intervals + 1) ? 1 : -1;
        }
        var bents = new ArrayList<Integer>();
        for (int i = 1; i < intervals; i++) {
            int mirror = intervals - i;
            int along = i <= mirror ? (i * length + intervals / 2) / intervals : length - (mirror * length + intervals / 2) / intervals;
            bents.add(seat + along);
        }
        return Optional.of(new Layout(width, depth, TIMBER, TIMBER_DECK, 0, List.of(), List.of(), List.copyOf(bents)));
    }

    /**
     * Arches and piers that fill the river exactly, mirrored about the middle: for every level of
     * the deck and every count of arches, the spans as even as the length allows (the odd columns
     * going to the middle arch, then in pairs outwards; an even count's odd one to the middle pier),
     * a grand bridge's middle arches {@link #CROWN} wider. The layout kept is the one whose spans
     * (a grand bridge's side arches) come nearest {@code target}, with the deck no
     * higher than its tallest arch needs; on a tie, the lower deck and the fewer arches.
     */
    private static Optional<Layout> arched(int width, int depth, int grade, int target, int gate) {
        Layout best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int deck = SPRING + 3; deck <= SPRING + rise(grade, MAX_OPENING) + 1; deck++) {
            int abutment = gate + deck - 2;
            int river = width - 2 * abutment;
            for (int count = grade == GRAND ? 3 : 1; river >= count * MIN_OPENING + (count - 1) * PIER; count++) {
                int crowned = grade == GRAND ? 2 - count % 2 : 0;
                int total = river - PIER * (count - 1) - CROWN * crowned;
                if (total < count * MIN_OPENING) {
                    break;
                }
                int base = total / count;
                int left = total % count;
                var spans = new int[count];
                var piers = new int[Math.max(0, count - 1)];
                Arrays.fill(spans, base);
                Arrays.fill(piers, PIER);
                int middle = count / 2;
                if (count % 2 == 1) {
                    spans[middle] += CROWN * crowned;
                    if (left % 2 == 1) {
                        spans[middle]++;
                        left--;
                    }
                    for (int j = 1; left > 0; j++, left -= 2) {
                        spans[middle - j]++;
                        spans[middle + j]++;
                    }
                } else {
                    spans[middle - 1] += CROWN * (crowned / 2);
                    spans[middle] += CROWN * (crowned / 2);
                    if (left % 2 == 1) {
                        piers[middle - 1]++;
                        left--;
                    }
                    for (int j = 0; left > 0; j++, left -= 2) {
                        spans[middle - 1 - j]++;
                        spans[middle + j]++;
                    }
                }
                int tallest = 0;
                boolean fits = true;
                for (int span : spans) {
                    tallest = Math.max(tallest, rise(grade, span));
                    fits &= span <= MAX_OPENING;
                }
                if (!fits || SPRING + tallest + 1 > deck) {
                    continue;
                }
                int score = 10 * Math.abs(base - target) + (deck - SPRING - 1 - tallest);
                if (score < bestScore) {
                    bestScore = score;
                    var arches = new ArrayList<Bay>();
                    var standing = new ArrayList<Bay>();
                    int x = abutment;
                    for (int i = 0; i < count; i++) {
                        arches.add(new Bay(x, spans[i], rise(grade, spans[i])));
                        x += spans[i];
                        if (i < count - 1) {
                            standing.add(new Bay(x, piers[i], 0));
                            x += piers[i];
                        }
                    }
                    best = new Layout(width, depth, grade, deck, gate, List.copyOf(arches), List.copyOf(standing), List.of());
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** The middle of a pier: its one middle column, or its two where it is even. */
    static List<Integer> noses(Bay pier) {
        int nose = pier.from() + pier.width() / 2;
        return pier.width() % 2 == 1 ? List.of(nose) : List.of(nose - 1, nose);
    }

    /** How high an arch of this span rises: half its span, a stone bridge's no more than {@link #STONE_RISE}. */
    static int rise(int grade, int span) {
        int round = (span + 1) / 2;
        return grade == GRAND ? round : Math.min(STONE_RISE, round);
    }

    /**
     * How high the arch's opening reaches over its springing in each of its columns: an ellipse
     * through the springing at both piers and the crown at the middle, at least one everywhere.
     */
    static int[] profile(Bay arch) {
        var heights = new int[arch.width()];
        double half = arch.width() / 2.0;
        double middle = (arch.width() - 1) / 2.0;
        for (int i = 0; i < arch.width(); i++) {
            double off = Math.abs(i - middle) / half;
            heights[i] = Math.max(1, (int) Math.round(arch.rise() * Math.sqrt(Math.max(0, 1 - off * off))));
        }
        return heights;
    }

    private static Grid voxelise(Layout layout, SimRandom trim) {
        var grid = new Grid(layout.width(), layout.height(), layout.depth());
        int width = layout.width();
        int depth = layout.depth();
        // The banks under the approaches, up to their level.
        for (int x = 0; x < width; x++) {
            if (!layout.onBank(x)) {
                continue;
            }
            for (int z = 0; z < depth; z++) {
                for (int y = 0; y <= BANK; y++) {
                    grid.set(x, y, z, Role.GROUND);
                }
            }
        }
        // The abutments: a wall of stone the deck rests on, faced to the river from the bed up.
        for (int x : new int[] {layout.abutment() - 1, width - layout.abutment()}) {
            for (int z = 0; z < depth; z++) {
                for (int y = 0; y < layout.deck(); y++) {
                    grid.set(x, y, z, Role.MASONRY);
                }
            }
        }
        if (layout.grade() == TIMBER) {
            timber(grid, layout, trim);
        } else {
            stone(grid, layout, trim);
            if (layout.gate() > 0) {
                gateways(grid, layout);
            }
        }
        way(grid, layout);
        weather(grid, trim);
        return grid;
    }

    /**
     * What one walks on from end to end: the landing on the bank, the flight up (each step on stone
     * laid over the bank) and the deck, with the air over it kept clear.
     */
    private static void way(Grid grid, Layout layout) {
        boolean timber = layout.grade() == TIMBER;
        for (int x = 0; x < layout.width(); x++) {
            int surface = layout.surface(x);
            for (int z = 0; z < layout.depth(); z++) {
                // The trestle's deck and steps run under its rails; a stone bridge's walk lies between its parapets.
                boolean walked = layout.walk(z) || (timber && !layout.onLanding(x));
                if (!walked) {
                    continue;
                }
                for (int y = BANK + 1; y < surface && layout.onBank(x); y++) {
                    if (grid.role(x, y, z) == Role.OUTSIDE) {
                        grid.set(x, y, z, Role.MASONRY);
                    }
                }
                if (layout.onLanding(x)) {
                    grid.set(x, surface, z, Role.PAVING);
                } else if (layout.onStep(x)) {
                    grid.set(x, surface, z, timber ? Role.STEP : Role.MASONRY_STAIR, layout.up(x));
                } else if (grid.role(x, surface, z) != Role.PAVING) {
                    grid.set(x, surface, z, timber ? Role.DECK : Role.PAVING);
                }
                if (!layout.walk(z)) {
                    continue;
                }
                for (int y = surface + 1; y <= surface + GATE_HEADROOM && y < grid.height(); y++) {
                    if (grid.role(x, y, z) == Role.OUTSIDE) {
                        grid.set(x, y, z, Role.CLEAR);
                    }
                }
            }
        }
    }

    /** The trestle: bents, stringers, the deck's edge rails with a post over each bent, lanterns. */
    private static void timber(Grid grid, Layout layout, SimRandom trim) {
        int width = layout.width();
        int depth = layout.depth();
        int deck = layout.deck();
        int seat = layout.abutment() - 1;
        var posted = new ArrayList<Integer>(List.of(0, depth - 1));
        if (depth >= 5) {
            posted.add(depth / 2);
        }
        for (int x = seat + 1; x < width - 1 - seat; x++) {
            for (int z : posted) {
                grid.set(x, deck - 1, z, Role.BEAM);
            }
        }
        for (int x : layout.bents()) {
            for (int z : posted) {
                for (int y = 0; y < deck - 1; y++) {
                    grid.set(x, y, z, Role.POST);
                }
            }
            for (int z = 0; z < depth; z++) {
                grid.set(x, deck - 1, z, Role.BEAM);
            }
            // Knee braces: a block of the frame either side of each post, under the stringer.
            for (int z : posted) {
                for (int knee : new int[] {x - 1, x + 1}) {
                    if (knee > seat && knee < width - 1 - seat && !layout.bents().contains(knee)) {
                        grid.set(knee, deck - 2, z, Role.BEAM);
                    }
                }
            }
        }
        // Every other bent carries a lantern, the beat starting at either end as the seed has it.
        int lit = trim.nextInt(2);
        for (int x = 0; x < width; x++) {
            int surface = layout.surface(x);
            boolean head = layout.end(x) == seat;
            int bent = layout.bents().indexOf(x);
            for (int z : new int[] {0, depth - 1}) {
                if (layout.end(x) == 0) {
                    // A newel post at the foot of each flight, a lantern on it.
                    for (int y = BANK + 1; y <= BANK + NEWEL; y++) {
                        grid.set(x, y, z, Role.POST);
                    }
                    grid.set(x, BANK + NEWEL + 1, z, Role.LANTERN);
                } else if (head || bent >= 0) {
                    grid.set(x, surface + 1, z, Role.POST);
                    if (head || Math.min(bent, layout.bents().size() - 1 - bent) % 2 == lit) {
                        grid.set(x, surface + 2, z, Role.LANTERN);
                    }
                } else {
                    grid.set(x, surface + 1, z, Role.RAIL);
                }
            }
        }
    }

    /** The stone bridge: arches, piers and their cutwaters, the spandrels, the cornice and the parapets. */
    private static void stone(Grid grid, Layout layout, SimRandom trim) {
        int width = layout.width();
        int depth = layout.depth();
        int deck = layout.deck();
        boolean grand = layout.grade() == GRAND;
        for (var arch : layout.arches()) {
            var heights = profile(arch);
            for (int i = 0; i < arch.width(); i++) {
                int x = arch.from() + i;
                int top = SPRING - 1 + heights[i];
                // The neighbour towards the crown: where it is higher, this ring stone is a corbel, rounding the haunch.
                int inward = 2 * i < arch.width() - 1 ? i + 1 : 2 * i > arch.width() - 1 ? i - 1 : i;
                boolean haunch = heights[inward] > heights[i];
                var back = 2 * i < arch.width() - 1 ? Facing.WEST : Facing.EAST;
                for (int z = 1; z < depth - 1; z++) {
                    boolean face = z == 1 || z == depth - 2;
                    for (int y = top + 1; y < deck; y++) {
                        Role role = y == top + 1 ? (haunch ? Role.CORBEL : face ? Role.DRESSED : Role.MASONRY)
                                : y == top + 2 && face ? Role.DRESSED
                                : Role.MASONRY;
                        grid.set(x, y, z, role, role == Role.CORBEL ? back : Facing.NORTH);
                    }
                }
            }
        }
        for (var pier : layout.piers()) {
            var noses = noses(pier);
            int noseFrom = noses.getFirst();
            int nose = noses.getLast();
            for (int x = pier.from(); x <= pier.to(); x++) {
                for (int z = 1; z < depth - 1; z++) {
                    boolean face = z == 1 || z == depth - 2;
                    boolean quoin = face && (x == pier.from() || x == pier.to());
                    for (int y = 0; y < deck; y++) {
                        // The impost: a course of dressed stone along the pier's face where the arches spring.
                        grid.set(x, y, z, quoin && y <= SPRING || face && y == SPRING ? Role.DRESSED : Role.MASONRY);
                    }
                }
                // The cutwaters, upstream and down: a nose of stone with a step either side, capped by a slope.
                boolean isNose = x >= noseFrom && x <= nose;
                for (int z : new int[] {0, depth - 1}) {
                    for (int y = 0; y <= SPRING; y++) {
                        if (isNose) {
                            grid.set(x, y, z, Role.MASONRY);
                        } else {
                            grid.set(x, y, z, Role.MASONRY_STAIR, x < noseFrom ? Facing.EAST : Facing.WEST);
                        }
                    }
                    if (!grand) {
                        grid.set(x, SPRING + 1, z, Role.MASONRY_STAIR, layout.inwards(z));
                    }
                }
            }
        }
        if (grand) {
            grand(grid, layout);
            return;
        }
        // The cornice: a corbel table along each side under the parapet, from abutment to abutment.
        int seat = layout.abutment() - 1;
        for (int x = seat + 1; x < width - 1 - seat; x++) {
            for (int z : new int[] {0, depth - 1}) {
                grid.set(x, deck, z, Role.CORBEL, layout.inwards(z));
            }
        }
        // A lantern on a pillar over every pier, or over every other one where the seed would have fewer.
        boolean everyPier = trim.nextInt(2) == 0;
        for (int i = 0; i < layout.piers().size(); i++) {
            var pier = layout.piers().get(i);
            int mirror = layout.piers().size() - 1 - i;
            boolean lit = everyPier || Math.min(i, mirror) % 2 == 0;
            for (int nose : noses(pier)) {
                for (int z : new int[] {0, depth - 1}) {
                    grid.set(nose, deck + 1, z, Role.DRESSED);
                    if (lit) {
                        grid.set(nose, deck + 2, z, Role.LANTERN);
                    }
                }
            }
        }
        parapets(grid, layout);
    }

    /**
     * What a grand bridge has more: the piers carried up as buttresses to refuges off the walk,
     * corbelled out at deck level, each with a lamp post in its parapet; a string course and the
     * parapets on the arches' faces, a corbel table at their foot.
     */
    private static void grand(Grid grid, Layout layout) {
        int width = layout.width();
        int depth = layout.depth();
        int deck = layout.deck();
        int seat = layout.abutment() - 1;
        for (int x = seat; x <= width - 1 - seat; x++) {
            for (int z : new int[] {0, depth - 1}) {
                grid.set(x, deck, z, Role.CORBEL, layout.inwards(z));
            }
            for (int z : new int[] {1, depth - 2}) {
                grid.set(x, deck, z, Role.DRESSED);
            }
        }
        for (var pier : layout.piers()) {
            for (int z : new int[] {0, depth - 1}) {
                for (int x = pier.from(); x <= pier.to(); x++) {
                    boolean quoin = x == pier.from() || x == pier.to();
                    for (int y = SPRING + 1; y <= deck; y++) {
                        grid.set(x, y, z, quoin || y == deck ? Role.DRESSED : Role.MASONRY);
                    }
                }
                grid.set(pier.from() - 1, deck, z, Role.CORBEL, Facing.EAST);
                grid.set(pier.to() + 1, deck, z, Role.CORBEL, Facing.WEST);
                for (int x = pier.from() - 1; x <= pier.to() + 1; x++) {
                    grid.set(x, deck + 1, z, Role.PARAPET);
                }
                // The lamp post: a dressed block in the parapet, a shaft of wall over it and the lantern on top.
                for (int nose : noses(pier)) {
                    grid.set(nose, deck + 1, z, Role.DRESSED);
                    grid.set(nose, deck + 2, z, Role.PARAPET);
                    grid.set(nose, deck + 3, z, Role.LANTERN);
                }
            }
            // The refuge's floor: the walk opens into the bay over the buttress.
            for (int z : new int[] {1, depth - 2}) {
                for (int x = pier.from(); x <= pier.to(); x++) {
                    grid.set(x, deck, z, Role.PAVING);
                    grid.set(x, deck + 1, z, Role.CLEAR);
                }
            }
        }
        parapets(grid, layout);
        // Over the refuges the parapet stands back on the buttresses: the face's own gives way.
        for (var pier : layout.piers()) {
            for (int z : new int[] {1, depth - 2}) {
                for (int x = pier.from(); x <= pier.to(); x++) {
                    for (int y = deck + 1; y <= deck + GATE_HEADROOM; y++) {
                        grid.set(x, y, z, Role.CLEAR);
                    }
                }
            }
        }
    }

    /**
     * The parapets along the edge rows, stepping down the flights to a pillar with a lantern at the
     * foot of each (where there is no gateway), a dressed pillar at each bridge head.
     */
    private static void parapets(Grid grid, Layout layout) {
        int width = layout.width();
        int seat = layout.abutment() - 1;
        for (int x = 0; x < width; x++) {
            int end = layout.end(x);
            if (end < layout.gate()) {
                continue;
            }
            int surface = layout.surface(x);
            for (int z : new int[] {layout.edge(), layout.depth() - 1 - layout.edge()}) {
                if (end == 0) {
                    grid.set(x, BANK, z, Role.MASONRY);
                    for (int y = BANK + 1; y <= BANK + NEWEL; y++) {
                        grid.set(x, y, z, Role.DRESSED);
                    }
                    grid.set(x, BANK + NEWEL + 1, z, Role.LANTERN);
                    continue;
                }
                for (int y = BANK + 1; y <= surface && layout.onBank(x); y++) {
                    if (grid.role(x, y, z) == Role.OUTSIDE || grid.role(x, y, z) == Role.GROUND) {
                        grid.set(x, y, z, Role.MASONRY);
                    }
                }
                if (end == layout.gate() && grid.role(x, surface, z) == Role.GROUND) {
                    grid.set(x, surface, z, Role.MASONRY);
                }
                if (grid.role(x, surface + 1, z) == Role.OUTSIDE) {
                    grid.set(x, surface + 1, z, end == seat ? Role.DRESSED : Role.PARAPET);
                }
            }
        }
    }

    /**
     * A grand bridge's gateways: at each end, over the landing, two piers of stone either side of
     * the walk, a dressed lintel across them and a roof of the palette's wood over it all, its
     * ridge across the crossing and its eaves overhanging the piers on every side.
     */
    private static void gateways(Grid grid, Layout layout) {
        int width = layout.width();
        int depth = layout.depth();
        int lintel = BANK + 1 + GATE_HEADROOM;
        for (int x = 0; x < width; x++) {
            int end = layout.end(x);
            if (end >= GATE) {
                continue;
            }
            boolean outer = end == 0 || end == GATE - 1;
            var towardsRidge = (end <= 1) == (x < width / 2) ? Facing.EAST : Facing.WEST;
            for (int z = 0; z < depth; z++) {
                boolean pierRow = z == 1 || z == depth - 2;
                if (!outer) {
                    if (pierRow) {
                        for (int y = BANK; y < lintel; y++) {
                            boolean quoin = y == BANK || y == lintel - 1;
                            grid.set(x, y, z, quoin ? Role.DRESSED : Role.MASONRY);
                        }
                    }
                    if (z > 0 && z < depth - 1) {
                        grid.set(x, lintel, z, Role.DRESSED);
                        grid.set(x, lintel + 1, z, Role.MASONRY);
                    }
                    grid.set(x, lintel + 2, z, Role.ROOF, towardsRidge);
                } else {
                    grid.set(x, lintel + 1, z, Role.ROOF, towardsRidge);
                }
            }
        }
    }

    /** Stone at the waterline gone mossy, and here and there above it: the bridge is never all of one stone. */
    private static void weather(Grid grid, SimRandom trim) {
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    int roll = trim.nextInt(8);
                    if (grid.role(x, y, z) == Role.MASONRY && (y <= BANK ? roll < 4 : roll == 0)) {
                        grid.set(x, y, z, Role.WEATHERED);
                    }
                }
            }
        }
    }

    /**
     * Whether the agent walks across: from where it stands on the west bank's landing, a step up or
     * a drop down at a time (stairs and slabs are steps, a parapet's wall is too high to get onto),
     * to where it stands on the east bank's. Nothing outside the grid counts: no land around, the
     * river carries nobody.
     */
    public static boolean crossable(Grid grid, AgentProfile agent) {
        int width = grid.width();
        int depth = grid.depth();
        int height = grid.height();
        var reached = new boolean[width * depth * (height + agent.height())];
        var queue = new ArrayDeque<int[]>();
        for (int z = 0; z < depth; z++) {
            if (stands(grid, 0, BANK + 1, z, agent)) {
                reached[((BANK + 1) * depth + z) * width] = true;
                queue.add(new int[] {0, BANK + 1, z});
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (cell[0] == width - 1 && cell[1] == BANK + 1) {
                return true;
            }
            for (var facing : Facing.values()) {
                int x = cell[0] + facing.dx();
                int z = cell[2] + facing.dz();
                if (x < 0 || x >= width || z < 0 || z >= depth) {
                    continue;
                }
                for (int y = cell[1] - agent.maxDrop(); y <= cell[1] + agent.stepUp(); y++) {
                    if (y < 1 || y >= height + agent.height()) {
                        continue;
                    }
                    int index = (y * depth + z) * width + x;
                    if (reached[index] || !stands(grid, x, y, z, agent) || !clearBetween(grid, cell, x, y, z, agent)) {
                        continue;
                    }
                    reached[index] = true;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
        return false;
    }

    private static boolean stands(Grid grid, int x, int y, int z, AgentProfile agent) {
        var under = grid.role(x, y - 1, z);
        if (!under.solid() || under == Role.PARAPET || !grid.holds(x, y - 1, z)) {
            return false;
        }
        for (int over = y; over < y + agent.height(); over++) {
            if (!open(grid, x, over, z, agent)) {
                return false;
            }
        }
        return true;
    }

    private static boolean clearBetween(Grid grid, int[] from, int x, int y, int z, AgentProfile agent) {
        for (int over = from[1] + agent.height(); over < y + agent.height(); over++) {
            if (!open(grid, from[0], over, from[2], agent)) {
                return false;
            }
        }
        for (int over = y + agent.height(); over < from[1] + agent.height(); over++) {
            if (!open(grid, x, over, z, agent)) {
                return false;
            }
        }
        return true;
    }

    private static boolean open(Grid grid, int x, int y, int z, AgentProfile agent) {
        if (!grid.holds(x, y, z)) {
            return true;
        }
        var role = grid.role(x, y, z);
        return switch (role.matter()) {
            case OPEN -> role != Role.LANTERN;
            case DOOR -> agent.opensDoors();
            case SOLID, FURNITURE -> false;
        };
    }
}
