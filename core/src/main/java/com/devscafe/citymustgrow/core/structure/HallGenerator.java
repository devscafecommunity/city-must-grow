package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.structure.HallMassing.Composition;
import com.devscafe.citymustgrow.core.structure.HallMassing.Rect;
import com.devscafe.citymustgrow.core.structure.HallMassing.Roof;
import com.devscafe.citymustgrow.core.structure.HallMassing.Skin;
import com.devscafe.citymustgrow.core.structure.HallMassing.Volume;
import java.util.ArrayList;
import java.util.List;

/**
 * The seat of a village, which grows with it: a hall, then a fortified manor, then a castle. The
 * recipe's floors are its grade.
 *
 * <ol>
 *   <li>A <em>hall</em>: a long timber building of two storeys' height under a tall roof, a wing
 *       bringing its door forward under a gable of its own (a T in plan), dormers on the wider
 *       ones, a balcony or a hood over the door, a chimney at a gable end.</li>
 *   <li>A <em>manor</em>: the same hall on a ground floor of stone with a timber upper floor out
 *       over it on stone brackets (a jetty), and at one corner a tower of stone whose timber top
 *       stands out over its shaft under a steep spire; a walled forecourt with a gate where the lot
 *       leaves room before it.</li>
 *   <li>A <em>castle</em>: a curtain wall with a walk behind its merlons round a courtyard, a tower
 *       at each corner under a spire overhanging on corbels, a gatehouse with gates in its passage
 *       and a parapet on corbels, and at the back of the courtyard a keep of stone crowned by a
 *       parapet with a timber roof inside it, its door brought forward by a wing.</li>
 * </ol>
 *
 * <p>Whatever the grade, the door is in the middle of one of the long sides, which is the front,
 * the same side for the same seed: a seat grown a grade keeps its axis and the way it faces. Every
 * roof overhangs its walls (in a palette that builds flat, the roofs are decks behind parapets).
 * The building is put together from volumes ({@link HallMassing}) drawn with the door to the south
 * and turned to its front at the end. Beds, if any are asked for, go along the walls of the hall
 * or the keep; lights wherever a room would be left dark.
 *
 * <p>It is decided in the generator's steps, each from its own random stream: the front
 * ({@link Phase#FACADE}), the volumes ({@link Phase#MASSING}), the dressing ({@link Phase#TRIM}),
 * the beds ({@link Phase#INTERIOR}); then the cells are checked ({@link VoxelValidator}).
 */
public final class HallGenerator implements StructureGenerator {

    public static final String TYPE = "hall";
    public static final int VERSION = 3;
    public static final int MIN_SIZE = 11;
    public static final int MAX_SIZE = 41;
    public static final int MAX_GRADE = 3;
    public static final int MAX_BEDS = 8;
    /** The smallest side a seat of each grade (1 to 3) is raised on. */
    static final int HALL_FROM = 11;
    static final int MANOR_FROM = 15;
    static final int CASTLE_FROM = 23;

    /** The longest and the deepest a hall's (and a manor's) main body grows; a larger lot is its grounds. */
    static final int MAX_LENGTH = 23;
    static final int MAX_DEPTH = 11;
    /** A manor's storeys: stone up to its band, timber above. */
    static final int MANOR_PLATE = 5;
    static final int MANOR_TOP = 8;
    /** The top of the curtain wall of a castle; its walk is a level higher. */
    static final int CURTAIN = 6;
    /** How far a wing brings the door forward of a manor's or a keep's front wall. */
    static final int WING = 3;
    /** The ranges against a castle's side curtains: as wide, and at the least as long. */
    static final int RANGE_WIDTH = 7;
    static final int RANGE_LENGTH = 7;
    /** How far a keep's wing brings its door forward, short of the gatehouse. */
    static final int KEEP_WING = 2;
    /** A torch's light reaches this far before it is too dim to keep the night's creatures from appearing. */
    static final int LIT = 6;

    /** A cell of the ground. */
    private record Cell(int x, int z) {
    }

    /** A bed: its foot, and the way from its foot to its head. */
    private record Bed(Cell foot, Facing facing) {

        Cell head() {
            return new Cell(foot.x() + facing.dx(), foot.z() + facing.dz());
        }
    }

    /**
     * The numbers the volumes are drawn from, drawn all at once and always in this order, so a seat
     * of another grade (which uses some and not others) gets the same ones from the same seed.
     */
    private record Draws(boolean deepWing, boolean tall, boolean dormers, boolean chimneyEast, boolean towerEast,
                         boolean balcony, boolean wideKeep) {

        static Draws of(SimRandom random) {
            return new Draws(random.nextInt(2) == 0, random.nextInt(2) == 0, random.nextInt(3) != 0,
                    random.nextInt(2) == 0, random.nextInt(2) == 0, random.nextInt(2) == 0, random.nextInt(2) == 0);
        }
    }

    /** A seat drawn with its front to the south: its cells, its door and the volume its beds go in. */
    private record Drawn(Composition composition, Cell door, Volume home) {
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

    /** The smallest side a seat of the grade stands on. */
    public static int minSide(int grade) {
        return switch (grade) {
            case 1 -> HALL_FROM;
            case 2 -> MANOR_FROM;
            default -> CASTLE_FROM;
        };
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        var drafted = draft(recipe);
        if (!(drafted instanceof Outcome.Built built)) {
            return drafted;
        }
        var flaws = VoxelValidator.check(built.plan(), List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        if (!flaws.isEmpty()) {
            return new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
        }
        // Sound as it stands; then the council's table and the archive, which leave it so.
        return new Outcome.Built(Furnishing.furnish(built.plan(), Furnishing.Use.HALL, Phase.FURNISHING.random(recipe.seed())));
    }

    /** The seat a recipe gives, before its cells are checked. */
    static Outcome draft(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a hall of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        int grade = recipe.floors();
        if (grade > MAX_GRADE || recipe.beds() > MAX_BEDS) {
            return new Outcome.Inviable(Phase.PROGRAM, "a hall has a grade of 1 to " + MAX_GRADE + " and up to "
                    + MAX_BEDS + " beds");
        }
        int narrow = Math.min(recipe.width(), recipe.depth());
        if (narrow < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a hall is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        if (narrow < minSide(grade)) {
            return new Outcome.Inviable(Phase.MASSING, "a seat of grade " + grade + " needs " + minSide(grade)
                    + " a side");
        }
        // The front is one of the long sides (any side of a square lot): the door is drawn to the south and turned there.
        int draw = Phase.FACADE.random(recipe.seed()).nextInt(4);
        int turns = recipe.width() > recipe.depth() ? 2 * (draw % 2)
                : recipe.depth() > recipe.width() ? 1 + 2 * (draw % 2) : draw;
        int across = turns % 2 == 0 ? recipe.width() : recipe.depth();
        int deep = turns % 2 == 0 ? recipe.depth() : recipe.width();
        var draws = Draws.of(Phase.MASSING.random(recipe.seed()));
        boolean flat = palette.get().flatRoofed();
        var trim = Phase.TRIM.random(recipe.seed());
        var drawn = switch (grade) {
            case 1 -> hall(across, deep, draws, flat, trim);
            case 2 -> manor(across, deep, draws, flat, trim);
            default -> castle(across, deep, draws, flat, trim);
        };
        return finish(recipe, drawn, turns);
    }

    private static Outcome finish(StructureRecipe recipe, Drawn drawn, int turns) {
        var composition = drawn.composition();
        var grid = composition.grid();
        var door = drawn.door();
        var inside = new Cell(door.x(), door.z() - 1);
        var beds = beds(composition, drawn.home(), inside, recipe.beds());
        if (beds.size() < recipe.beds()) {
            return new Outcome.Inviable(Phase.INTERIOR, "no place for " + recipe.beds() + " beds");
        }
        for (var bed : beds) {
            grid.set(bed.foot().x(), 1, bed.foot().z(), Role.BED_FOOT, bed.facing());
            grid.set(bed.head().x(), 1, bed.head().z(), Role.BED_HEAD, bed.facing());
        }
        var lights = lights(composition, inside);
        for (var light : lights) {
            grid.set(light.x(), 1, light.z(), Role.LIGHT);
        }
        var anchors = new ArrayList<Anchor>();
        anchors.add(new Anchor(Anchor.Kind.ENTRANCE, door.x(), 1, door.z(), Facing.SOUTH));
        for (var bed : beds) {
            anchors.add(new Anchor(Anchor.Kind.BED, bed.foot().x(), 1, bed.foot().z(), bed.facing()));
        }
        for (var light : lights) {
            anchors.add(new Anchor(Anchor.Kind.LIGHT, light.x(), 1, light.z(), Facing.NORTH));
        }
        var cells = composition.cropped();
        var front = Facing.SOUTH;
        for (int turn = 0; turn < turns; turn++) {
            int depth = cells.depth();
            anchors.replaceAll(anchor -> new Anchor(anchor.kind(), depth - 1 - anchor.z(), anchor.y(), anchor.x(),
                    anchor.facing().rotated(1)));
            cells = turned(cells);
            front = front.rotated(1);
        }
        return new Outcome.Built(new StructurePlan(recipe, cells, front, anchors));
    }

    // ---- Grade 1: the hall. ----

    private static Drawn hall(int across, int deep, Draws draws, boolean flat, SimRandom trim) {
        int wing = deep < 13 || !draws.deepWing() ? 2 : 3;
        int depth = odd(Math.min(MAX_DEPTH, deep - 2 - wing));
        // A deep hall's roof is tall: its walls are too, or it squats under it.
        int top = draws.tall() || depth >= 9 ? 6 : 5;
        int plate = top - 2;
        int length = Math.min(across - 2, MAX_LENGTH - (across % 2 == 0 ? 1 : 0));
        boolean dormered = draws.dormers() && !flat && depth >= 9;
        // Dormers want the front either side of the wing: a wing of five leaves them room on a shorter hall.
        int wingWidth = wingWidth(across, depth, dormered && length < 23 ? 5 : length - 6);
        // The whole of it centred on the lot, the overhangs included.
        int back = 1 + (deep - (depth + wing + 2)) / 2;
        var main = Rect.centred(across, length, back, depth);
        int ridge = main.z0() + depth / 2;
        int front = main.z1() + wing;
        var roof = flat ? Roof.FLAT : Roof.GABLE_X;
        var composition = new Composition(across, deep, heightFor(top + depth / 2 + 4));
        var body = composition.add(new Volume(main, main, plate, top, roof, 1, 1, Skin.TIMBER, false));
        var wingRect = Rect.centred(across, wingWidth, ridge, front - ridge + 1);
        var porch = composition.add(new Volume(wingRect, wingRect, plate, top, flat ? Roof.FLAT : Roof.GABLE_Z, 1, 1,
                Skin.TIMBER, false));
        var dormers = new ArrayList<Volume>();
        if (dormered) {
            int west = wingRect.x0() - 3;
            int east = wingRect.x1() + 3;
            if (west - 2 >= main.x0() + 2) {
                for (int x0 : new int[] {west - 2, east}) {
                    dormers.add(composition.add(Volume.plain(new Rect(x0, ridge, x0 + 2, main.z1()), top + 2,
                            Roof.GABLE_Z, 1, 1, Skin.TIMBER, false)));
                }
            }
        }
        composition.draw();
        var door = new Cell((across - 1) / 2, front);
        door(composition, door, false);
        for (var volume : List.of(body, porch)) {
            composition.windows(volume, 2, plate - 2, 2);
            composition.windows(volume, plate + 1, top - plate - 1, 2);
        }
        for (var dormer : dormers) {
            composition.windows(dormer, top + 1, 1, 1);
        }
        attic(composition, body, ridge);
        shutters(composition, 2);
        if (flat) {
            composition.crenellate(body, false);
            composition.crenellate(porch, false);
        } else {
            chimney(composition, draws.chimneyEast() ? main.x1() + 1 : main.x0() - 1, ridge, body.peak() + 2);
            belfry(composition, door.x(), ridge, body.peak());
        }
        if (draws.balcony()) {
            balcony(composition, door, plate);
        } else {
            hood(composition, door, 3);
        }
        path(composition, door.x(), across, front + 1, deep - 1);
        posts(composition, door, across, front + 2);
        bushes(composition, List.of(body, porch), door, trim);
        return new Drawn(composition, door, body);
    }

    // ---- Grade 2: the manor. ----

    private static Drawn manor(int across, int deep, Draws draws, boolean flat, SimRandom trim) {
        int length = Math.min(across - 6, MAX_LENGTH + 2 - (across % 2 == 0 ? 1 : 0));
        int tower = across >= 25 && deep >= 21 ? 7 : 5;
        // The tower stands at a front corner where the front is long enough to keep it clear of the wing, else at a back one.
        boolean towerFront = length - 2 * tower - 2 >= 5;
        int back = towerFront ? 2 : 4;
        int wing = WING;
        int depth = odd(Math.min(MAX_DEPTH, deep - back - (wing + 2)));
        if (depth < 7) {
            wing = 0;
            depth = odd(Math.min(MAX_DEPTH, deep - back - (towerFront ? 4 : 2)));
        }
        int reach = wing > 0 ? wing + 2 : towerFront ? 4 : 2;
        int yard = deep - 1 - (back + depth - 1 + reach);
        if (yard < 4) {
            // No room for a forecourt: the manor stands in the middle of its lot.
            back += yard / 2;
        }
        var main = Rect.centred(across, length, back, depth);
        int ridge = main.z0() + depth / 2;
        var roof = flat ? Roof.FLAT : Roof.GABLE_X;
        var hall = new Volume(main, main.grown(0, 1, 0, 1), MANOR_PLATE, MANOR_TOP, roof, 1, 1, Skin.MANOR, false);
        // The tower's timber top stands clear over the hall's ridge (over its parapet, where it is flat).
        int towerPlate = Math.max(hall.peak(), MANOR_TOP + 2) + 2;
        var composition = new Composition(across, deep, heightFor(towerPlate + 4 + tower + 2));
        var body = composition.add(hall);
        Volume porch = null;
        int front = main.z1();
        if (wing > 0) {
            front = main.z1() + wing;
            int room = towerFront ? length - 2 * tower - 2 : length - 6;
            var wingRect = Rect.centred(across, wingWidth(across, depth + 2, room), ridge, front - ridge + 1);
            porch = composition.add(new Volume(wingRect, wingRect.grown(0, 0, 0, 1), MANOR_PLATE, MANOR_TOP,
                    flat ? Roof.FLAT : Roof.GABLE_Z, 1, 1, Skin.MANOR, false));
        }
        int tx0 = draws.towerEast() ? main.x1() + 2 - tower : main.x0() - 1;
        int tz0 = towerFront ? main.z1() + 3 - tower : main.z0() - 2;
        var shaft = new Rect(tx0, tz0, tx0 + tower - 1, tz0 + tower - 1);
        var keep = composition.add(new Volume(shaft, shaft.grown(1), towerPlate, towerPlate + 3,
                flat ? Roof.FLAT : Roof.HIP, 2, 1, Skin.MANOR, true));
        composition.draw();
        var door = new Cell((across - 1) / 2, front);
        door(composition, door, true);
        var halls = porch == null ? List.of(body) : List.of(body, porch);
        for (var volume : halls) {
            composition.windows(volume, 2, 2, 2);
            composition.windows(volume, MANOR_PLATE + 1, 2, 2);
            composition.jettyCorbels(volume);
        }
        for (int y = 3; y < towerPlate - 1; y += 4) {
            composition.windows(keep, y, 1, 2);
        }
        composition.windows(keep, towerPlate + 1, 2, 2);
        composition.jettyCorbels(keep);
        attic(composition, body, ridge);
        if (flat) {
            composition.crenellate(body, false);
            if (porch != null) {
                composition.crenellate(porch, false);
            }
            composition.crenellate(keep, true);
        } else {
            composition.finial(keep);
            chimney(composition, draws.towerEast() ? main.x0() - 1 : main.x1() + 1, ridge, body.peak() + 2);
        }
        if (porch == null) {
            hood(composition, door, 3);
        }
        int frontEdge = Math.max(porch == null ? main.z1() + 2 : front + 2, towerFront ? shaft.z1() + 2 : 0);
        if (deep - 1 - frontEdge >= 4) {
            forecourt(composition, across, deep, door, frontEdge + 2);
        } else {
            posts(composition, door, across, front + 2);
        }
        path(composition, door.x(), across, front + 1, deep - 1);
        bushes(composition, halls, door, trim);
        return new Drawn(composition, door, body);
    }

    // ---- Grade 3: the castle. ----

    private static Drawn castle(int across, int deep, Draws draws, boolean flat, SimRandom trim) {
        int tower = across >= 31 && deep >= 31 ? 7 : 5;
        int towerTop = CURTAIN + 6;
        int keepTop = CURTAIN + 8;
        int keepWidth = parity(Math.min(across - 2 * (tower + 3), draws.wideKeep() ? 17 : 15), across);
        int keepDepth = Math.min(13, deep - 15);
        var composition = new Composition(across, deep, heightFor(keepTop + 4 + keepWidth / 2 + tower));
        var keepRect = Rect.centred(across, keepWidth, 4, keepDepth);
        var keep = composition.add(new Volume(keepRect, keepRect, CURTAIN + 1, keepTop, Roof.FLAT, 1, 0, Skin.STONE,
                false));
        Volume attic = null;
        if (!flat) {
            attic = composition.add(Volume.plain(keepRect.grown(-2), keepTop + 2, Roof.GABLE_X, 1, 1, Skin.MANOR,
                    false));
        }
        int front = keepRect.z1() + KEEP_WING;
        int wingWidth = wingWidth(across, 7, keepWidth - 4);
        var wingRect = Rect.centred(across, wingWidth, keepRect.z1() - 1, front - keepRect.z1() + 2);
        var porch = composition.add(new Volume(wingRect, wingRect.grown(0, 0, 0, 1), MANOR_PLATE, MANOR_TOP,
                flat ? Roof.FLAT : Roof.GABLE_Z, 1, 1, Skin.MANOR, false));
        // Ranges of timber against the side curtains where the courtyard leaves room beside the wing: stores, stables.
        var ranges = new ArrayList<Volume>();
        int rangeFrom = keepRect.z1() + 3;
        int rangeTo = deep - 3 - tower;
        if (rangeTo - rangeFrom + 1 >= RANGE_LENGTH && wingRect.x0() - 2 > RANGE_WIDTH + 3) {
            for (int x0 : new int[] {3, across - 3 - RANGE_WIDTH}) {
                ranges.add(composition.add(Volume.plain(new Rect(x0, rangeFrom, x0 + RANGE_WIDTH - 1, rangeTo), 4,
                        flat ? Roof.FLAT : Roof.GABLE_Z, 1, 1, Skin.TIMBER, true)));
            }
        }
        var curtains = List.of(new Rect(2, 2, across - 3, 3), new Rect(2, deep - 4, across - 3, deep - 3),
                new Rect(2, 2, 3, deep - 3), new Rect(across - 4, 2, across - 3, deep - 3));
        var walls = new ArrayList<Volume>();
        for (var rect : curtains) {
            walls.add(composition.add(Volume.plain(rect, CURTAIN, Roof.FLAT, 1, 0, Skin.STONE, true)));
        }
        var towers = new ArrayList<Volume>();
        for (int tz : new int[] {1, deep - 1 - tower}) {
            for (int tx : new int[] {1, across - 1 - tower}) {
                var shaft = new Rect(tx, tz, tx + tower - 1, tz + tower - 1);
                towers.add(composition.add(new Volume(shaft, shaft, CURTAIN + 1, towerTop, flat ? Roof.FLAT : Roof.HIP,
                        2, 1, Skin.STONE, true)));
            }
        }
        int c = (across - 1) / 2;
        int passWest = across % 2 == 1 ? c - 1 : c;
        int passEast = c + 1;
        var gateRect = new Rect(passWest - 2, deep - 6, passEast + 2, deep - 2);
        var gatehouse = composition.add(new Volume(gateRect, gateRect, CURTAIN + 1, CURTAIN + 4, Roof.FLAT, 1, 0,
                Skin.STONE, true));
        // A turret on each corner of the keep, rising over its parapet to a spire of its own.
        var turrets = new ArrayList<Volume>();
        for (int tz : new int[] {keepRect.z0(), keepRect.z1()}) {
            for (int tx : new int[] {keepRect.x0(), keepRect.x1()}) {
                turrets.add(composition.add(Volume.plain(new Rect(tx - 1, tz - 1, tx + 1, tz + 1), keepTop + 4,
                        flat ? Roof.FLAT : Roof.HIP, 2, 1, Skin.STONE, true)));
            }
        }
        composition.carve(passWest, 1, gateRect.z0(), passEast, 3, gateRect.z1());
        composition.draw();
        var grid = composition.grid();
        var door = new Cell(c, front);
        door(composition, door, true);
        composition.windows(keep, 2, 2, 3);
        composition.windows(keep, CURTAIN + 3, 2, 3);
        composition.windows(porch, 2, 2, 2);
        composition.windows(porch, MANOR_PLATE + 1, 2, 2);
        composition.jettyCorbels(porch);
        for (var range : ranges) {
            composition.windows(range, 2, 1, 2);
            if (flat) {
                composition.crenellate(range, false);
            }
        }
        composition.windows(gatehouse, CURTAIN + 1, 1, 2);
        for (var shaft : towers) {
            composition.windows(shaft, 3, 1, 2);
            composition.windows(shaft, CURTAIN + 3, 1, 2);
        }
        composition.crenellate(keep, true);
        composition.crenellate(gatehouse, true);
        if (attic != null) {
            composition.windows(attic, keepTop + 1, 1, 2);
        } else {
            composition.crenellate(porch, false);
        }
        for (var turret : turrets) {
            if (flat) {
                composition.crenellate(turret, false);
            } else {
                composition.finial(turret);
            }
        }
        for (var shaft : towers) {
            if (flat) {
                composition.crenellate(shaft, true);
            } else {
                composition.eaveCorbels(shaft);
                composition.finial(shaft);
            }
        }
        merlons(composition, walls, across, deep);
        batter(composition, towers, walls, passWest, passEast, deep);
        // The gates across the outer end of the passage, an arch over each end.
        for (int x = passWest; x <= passEast; x++) {
            grid.set(x, 1, gateRect.z1(), Role.GATE, Facing.NORTH);
        }
        for (int z : new int[] {gateRect.z0(), gateRect.z1()}) {
            grid.set(passWest, 3, z, Role.CORBEL, Facing.WEST);
            grid.set(passEast, 3, z, Role.CORBEL, Facing.EAST);
        }
        path(composition, door.x(), across, front + 1, gateRect.z0() - 1);
        for (int x = passWest; x <= passEast; x++) {
            for (int z = front + 1; z < gateRect.z0(); z++) {
                if (grid.role(x, 0, z) == Role.GROUND) {
                    grid.set(x, 0, z, Role.PAVING);
                }
            }
        }
        posts(composition, door, across, front + 2);
        posts(composition, door, across, gateRect.z0() - 2);
        stores(composition, across, deep, tower, trim);
        return new Drawn(composition, door, keep);
    }

    // ---- Sizes. ----

    private static int odd(int n) {
        return n % 2 == 0 ? n - 1 : n;
    }

    /** {@code n}, or one less, so that it is centred exactly in a row of {@code across}. */
    private static int parity(int n, int across) {
        return (across - n) % 2 == 0 ? n : n - 1;
    }

    /**
     * The width of the wing with the door: up to seven (six on an even lot), narrower than the body
     * it is joined to so its ridge stays under the body's, and leaving {@code room} of the front.
     */
    private static int wingWidth(int across, int bodyDepth, int room) {
        int width = across % 2 == 1 ? Math.min(7, bodyDepth - 2) : Math.min(6, bodyDepth - 3);
        while (width > room && width > 4) {
            width -= 2;
        }
        return Math.max(across % 2 == 1 ? 3 : 4, width);
    }

    private static int heightFor(int highest) {
        // The belfry's finial stands six over the ridge.
        return highest + 6;
    }

    // ---- Dressing. ----

    /** A window high in each gable end, over the middle of the hall. */
    private static void attic(Composition composition, Volume body, int ridge) {
        if (body.roof() == Roof.FLAT) {
            return;
        }
        var grid = composition.grid();
        int y = body.top() + 2;
        var rect = body.upper();
        for (int x : new int[] {rect.x0(), rect.x1()}) {
            var out = x == rect.x0() ? Facing.WEST : Facing.EAST;
            if (grid.role(x, y, ridge) == Role.GABLE && composition.isRoom(x - out.dx(), y, ridge)
                    && composition.air(x + out.dx(), y, ridge)) {
                grid.set(x, y, ridge, Role.WINDOW, out);
            }
        }
    }

    /** Shutters folded back beside the windows of level {@code y} in the long walls, where the wall beside is plain. */
    private static void shutters(Composition composition, int y) {
        var grid = composition.grid();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                if (grid.role(x, y, z) != Role.WINDOW) {
                    continue;
                }
                var out = grid.facing(x, y, z);
                if (out.dx() != 0) {
                    continue;
                }
                for (var aside : new Facing[] {out.rotated(1), out.rotated(3)}) {
                    var beside = grid.role(x + aside.dx(), y, z + aside.dz());
                    if (beside == Role.WALL || beside == Role.MASONRY || beside == Role.GABLE) {
                        composition.put(x + aside.dx() + out.dx(), y, z + aside.dz() + out.dz(), Role.SHUTTER, out);
                    }
                }
            }
        }
    }

    /** A chimney of stone standing against a gable end, out through the verge to over the ridge. */
    private static void chimney(Composition composition, int x, int z, int top) {
        var grid = composition.grid();
        for (int y = 1; y <= top; y++) {
            grid.set(x, y, z, Role.CHIMNEY);
        }
        grid.set(x, 0, z, Role.PLINTH);
    }

    /**
     * The bell of the village's hall, in an open belfry astride the ridge over the door's axis: a post
     * at each corner, a little hipped roof on them that overhangs the posts by one (no roof ends flush
     * with what carries it), and a finial on that.
     */
    private static void belfry(Composition composition, int x, int z, int ridge) {
        var grid = composition.grid();
        for (int dz = -BELFRY_EAVES; dz <= BELFRY_EAVES; dz++) {
            for (int dx = -BELFRY_EAVES; dx <= BELFRY_EAVES; dx++) {
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                if (ring == 1 && dx != 0 && dz != 0) {
                    grid.set(x + dx, ridge + 1, z + dz, Role.POST);
                    grid.set(x + dx, ridge + 2, z + dz, Role.POST);
                }
                var up = Math.abs(dz) == ring ? (dz < 0 ? Facing.SOUTH : Facing.NORTH) : dx < 0 ? Facing.EAST : Facing.WEST;
                // The eaves on the posts' level of the roof, a ring higher over them, the ridge on top.
                int at = ridge + 3 + (BELFRY_EAVES - ring);
                if (ring == 0) {
                    grid.set(x + dx, at - 1, z + dz, Role.SHINGLE);
                    grid.set(x + dx, at, z + dz, Role.RIDGE);
                } else {
                    if (ring < BELFRY_EAVES) {
                        grid.set(x + dx, at - 1, z + dz, Role.SHINGLE);
                    }
                    grid.set(x + dx, at, z + dz, Role.ROOF, up);
                }
            }
        }
        grid.set(x, ridge + 1, z, Role.BELL);
        grid.set(x, ridge + 3 + BELFRY_EAVES + 1, z, Role.PARAPET);
    }

    /** How far the belfry's roof reaches from the bell: the posts at one, the eaves one past them. */
    private static final int BELFRY_EAVES = 2;

    /** The door, framed in dressed stone or in the frame's timber. */
    private static void door(Composition composition, Cell door, boolean stone) {
        var grid = composition.grid();
        for (int x : new int[] {door.x() - 1, door.x() + 1}) {
            for (int y = 1; y <= 2; y++) {
                if (!composition.isRoom(x, y, door.z()) && grid.role(x, y, door.z()).solid()) {
                    grid.set(x, y, door.z(), stone ? Role.DRESSED : Role.POST);
                }
            }
        }
        if (grid.role(door.x(), 3, door.z()).solid()) {
            grid.set(door.x(), 3, door.z(), stone ? Role.DRESSED : Role.BEAM);
        }
        grid.set(door.x(), 1, door.z(), Role.DOOR_LOWER, Facing.NORTH);
        grid.set(door.x(), 2, door.z(), Role.DOOR_UPPER, Facing.NORTH);
    }

    /** The cells either side of the axis a feature over the door spans: three on an odd lot, the middle two on an even one. */
    private static int[] span(Cell door, int across) {
        return across % 2 == 1 ? new int[] {door.x() - 1, door.x() + 1} : new int[] {door.x() - 1, door.x() + 2};
    }

    /** A balcony over the door at the upper floor: boards on two brackets, a rail along its edge. */
    private static void balcony(Composition composition, Cell door, int level) {
        int across = composition.grid().width();
        var span = span(door, across);
        int z = door.z() + 1;
        for (int x = span[0]; x <= span[1]; x++) {
            if (composition.put(x, level, z, Role.LEDGE)) {
                composition.put(x, level + 1, z, Role.RAIL);
            }
        }
        composition.put(span[0], level - 1, z, Role.CORBEL, Facing.NORTH);
        composition.put(span[1], level - 1, z, Role.CORBEL, Facing.NORTH);
    }

    /** A hood of the roof's steps over the door, leaning on the wall. */
    private static void hood(Composition composition, Cell door, int level) {
        var span = span(door, composition.grid().width());
        for (int x = span[0]; x <= span[1]; x++) {
            composition.put(x, level, door.z() + 1, Role.AWNING, Facing.NORTH);
        }
    }

    /** A paved way from {@code from} to {@code to} along the axis. */
    private static void path(Composition composition, int x, int across, int from, int to) {
        var grid = composition.grid();
        for (int z = from; z <= to; z++) {
            for (int along = x; along <= x + (across % 2 == 0 ? 1 : 0); along++) {
                if (grid.role(along, 0, z) == Role.GROUND) {
                    grid.set(along, 0, z, Role.PAVING);
                }
            }
        }
    }

    /** A lantern on a post either side of the way to the door. */
    private static void posts(Composition composition, Cell door, int across, int z) {
        var grid = composition.grid();
        if (z <= 0 || z >= grid.depth() - 1) {
            return;
        }
        for (int x : new int[] {door.x() - 2, door.x() + (across % 2 == 0 ? 3 : 2)}) {
            if (grid.role(x, 0, z) == Role.GROUND && composition.air(x, 1, z) && composition.air(x, 2, z)) {
                grid.set(x, 1, z, Role.RAIL);
                grid.set(x, 2, z, Role.LANTERN);
            }
        }
    }

    /**
     * A low wall round the forecourt, a course of stone under a balustrade, from the front of the lot
     * back to {@code back}, with a gate on the axis between two pillars that carry lanterns.
     */
    private static void forecourt(Composition composition, int across, int deep, Cell door, int back) {
        var grid = composition.grid();
        int z = deep - 2;
        var span = span(door, across);
        for (int x = 1; x <= across - 2; x++) {
            boolean gate = x >= span[0] && x <= span[1];
            boolean pillar = x == span[0] - 1 || x == span[1] + 1 || x == 1 || x == across - 2;
            if (gate) {
                composition.put(x, 1, z, Role.GATE, Facing.NORTH);
            } else if (pillar) {
                composition.put(x, 1, z, Role.DRESSED);
                composition.put(x, 2, z, Role.DRESSED);
                composition.put(x, 3, z, Role.LANTERN);
            } else {
                composition.put(x, 1, z, Role.MASONRY);
                composition.put(x, 2, z, Role.PARAPET);
            }
        }
        for (int x : new int[] {1, across - 2}) {
            for (int along = back; along < z; along++) {
                composition.put(x, 1, along, Role.MASONRY);
                composition.put(x, 2, along, Role.PARAPET);
            }
        }
    }

    /** Bushes at the foot of the halls' walls, one cell in three, never by a corner nor by the door. */
    private static void bushes(Composition composition, List<Volume> volumes, Cell door, SimRandom random) {
        var grid = composition.grid();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                boolean byWall = false;
                for (var volume : volumes) {
                    var base = volume.base();
                    for (var side : Facing.values()) {
                        int nx = x + side.dx();
                        int nz = z + side.dz();
                        byWall |= base.onEdge(nx, nz) && !base.isCorner(nx, nz) && !base.contains(x, z);
                    }
                }
                boolean byDoor = Math.abs(x - door.x()) <= 2 && Math.abs(z - door.z()) <= 2;
                // Drawn for every cell by a wall, so the bushes of one wall do not move when another changes.
                if (byWall && random.nextInt(3) == 0 && !byDoor && grid.role(x, 0, z) == Role.GROUND
                        && composition.air(x, 1, z) && composition.air(x, 2, z)) {
                    grid.set(x, 1, z, Role.BUSH);
                }
            }
        }
    }

    /** Merlons along the outer edge of the curtain's walk, every other cell. */
    private static void merlons(Composition composition, List<Volume> walls, int across, int deep) {
        int y = CURTAIN + 2;
        for (int x = 2; x <= across - 3; x++) {
            if (x % 2 == 0) {
                composition.put(x, y, 2, Role.MASONRY);
                composition.put(x, y, deep - 3, Role.MASONRY);
            }
        }
        for (int z = 2; z <= deep - 3; z++) {
            if (z % 2 == 0) {
                composition.put(2, y, z, Role.MASONRY);
                composition.put(across - 3, y, z, Role.MASONRY);
            }
        }
    }

    /** A sloping course of stone steps along the outer foot of the towers and the curtain, but before the gate. */
    private static void batter(Composition composition, List<Volume> towers, List<Volume> walls, int passWest,
                               int passEast, int deep) {
        var grid = composition.grid();
        var feet = new ArrayList<Rect>();
        for (var tower : towers) {
            feet.add(tower.base());
        }
        feet.add(new Rect(2, 2, grid.width() - 3, deep - 3));
        for (var foot : feet) {
            var ring = foot.grown(1);
            for (var cell : ring.ring()) {
                int x = cell[0];
                int z = cell[1];
                if (ring.isCorner(x, z) || (x >= passWest - 1 && x <= passEast + 1 && z >= deep - 6)) {
                    continue;
                }
                if (grid.holds(x, 0, z) && grid.role(x, 0, z) == Role.GROUND) {
                    composition.put(x, 1, z, Role.MASONRY_STAIR, ring.outward(x, z).rotated(2));
                }
            }
        }
    }

    /** Barrels and bales stacked against the curtain in the courtyard's corners. */
    private static void stores(Composition composition, int across, int deep, int tower, SimRandom random) {
        var grid = composition.grid();
        int west = tower + 2;
        int east = across - 3 - tower;
        int[][] corners = {{west, 4, 1, 1}, {east, 4, -1, 1}, {west, deep - 5, 1, -1}, {east, deep - 5, -1, -1}};
        for (var corner : corners) {
            for (int i = 0; i < 3; i++) {
                int x = corner[0] + (i == 1 ? corner[2] : 0);
                int z = corner[1] + (i == 2 ? corner[3] : 0);
                var role = random.nextInt(2) == 0 ? Role.CRATE : Role.HAY;
                if (grid.role(x, 0, z) == Role.GROUND && composition.air(x, 1, z) && composition.air(x, 2, z)) {
                    grid.set(x, 1, z, role);
                }
            }
        }
    }

    // ---- The rooms: beds and lights. ----

    /**
     * Beds along the walls of the home volume's ground floor: first along its back wall, their heads
     * against it, every other cell from the ends inwards, then along its side walls.
     */
    private static List<Bed> beds(Composition composition, Volume home, Cell inside, int wanted) {
        var grid = composition.grid();
        var rect = home.base();
        var places = new ArrayList<Bed>();
        int lo = rect.x0() + 1;
        int hi = rect.x1() - 1;
        while (lo <= hi) {
            places.add(new Bed(new Cell(lo, rect.z0() + 2), Facing.NORTH));
            if (hi != lo) {
                places.add(new Bed(new Cell(hi, rect.z0() + 2), Facing.NORTH));
            }
            lo += 2;
            hi -= 2;
        }
        for (int z = rect.z0() + 4; z < rect.z1() - 1; z += 2) {
            places.add(new Bed(new Cell(rect.x0() + 2, z), Facing.WEST));
            places.add(new Bed(new Cell(rect.x1() - 2, z), Facing.EAST));
        }
        var beds = new ArrayList<Bed>();
        var taken = new ArrayList<Cell>();
        for (var bed : places) {
            if (beds.size() == wanted) {
                break;
            }
            var head = bed.head();
            var wall = new Cell(head.x() + bed.facing().dx(), head.z() + bed.facing().dz());
            boolean fits = true;
            for (var cell : List.of(bed.foot(), head)) {
                fits &= composition.isRoom(cell.x(), 1, cell.z()) && grid.role(cell.x(), 1, cell.z()) == Role.CLEAR
                        && grid.role(cell.x(), 0, cell.z()) == Role.FLOOR && !cell.equals(inside)
                        && !taken.contains(cell);
                for (var side : Facing.values()) {
                    fits &= !taken.contains(new Cell(cell.x() + side.dx(), cell.z() + side.dz()));
                }
            }
            fits &= grid.role(wall.x(), 1, wall.z()).solid();
            if (fits) {
                beds.add(bed);
                taken.add(bed.foot());
                taken.add(head);
            }
        }
        return beds;
    }

    /**
     * Lights on the ground floor of every room: one in each cell farther than {@link #LIT} from any
     * light so far, taken row by row, so no corner indoors is left dark.
     */
    private static List<Cell> lights(Composition composition, Cell inside) {
        var grid = composition.grid();
        var lights = new ArrayList<Cell>();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                if (!composition.isRoom(x, 1, z) || grid.role(x, 1, z) != Role.CLEAR
                        || grid.role(x, 0, z) != Role.FLOOR || (x == inside.x() && z == inside.z())) {
                    continue;
                }
                int nx = x;
                int nz = z;
                if (lights.stream().allMatch(light -> Math.abs(light.x() - nx) + Math.abs(light.z() - nz) > LIT)) {
                    lights.add(new Cell(x, z));
                }
            }
        }
        return lights;
    }

    // ---- Turning. ----

    /** The grid turned a quarter clockwise, seen from above: x becomes z, z becomes the far side of x. */
    private static Grid turned(Grid grid) {
        var turned = new Grid(grid.depth(), grid.height(), grid.width());
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    turned.set(grid.depth() - 1 - z, y, x, grid.role(x, y, z), grid.facing(x, y, z).rotated(1));
                }
            }
        }
        return turned;
    }
}
