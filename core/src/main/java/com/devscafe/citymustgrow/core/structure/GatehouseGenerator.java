package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * The gatehouse of the village's wall: two square towers astride the wall line, either side of a
 * passage {@link #GATE_WIDTH} wide (the wall's own gateway), joined over it by an arch and a room
 * the wall's walk goes through, with a walkway on its roof behind merlons, corbelled out over the
 * field like a machicolation. The towers rise a storey or two over the walkway under roofs that
 * overhang them all round (crowns of merlons, in a palette that builds flat), lanterns light the
 * way in, and the gate's leaves stand swung back against the towers.
 *
 * <p>The passage is kept clear, paved, and at least two high across its whole width: villagers do
 * not open gates, so the gate is left open for good and its leaves are dressing beside the way,
 * not in it (a gate the village could shut would be a matter of the defense, not of the drawing).
 *
 * <p>It is drawn with the wall running north to south (along z) through the towers' middle
 * column and the passage running west to east through the middle of the grid, the field to the
 * west ({@link StructurePlan#front} is west, the way out). The recipe's width is across the wall
 * (the passage's length), its depth along it. Each tower has a door onto the wall's walk on its far
 * side at {@link #WALK}, an {@link Anchor.Kind#ENTRANCE} anchor facing north or south with a stub of
 * the wall from it to the edge of the grid ({@link WallTowerGenerator#walkDoors}); the room over the
 * passage joins the two at the same level, so the walk runs on through the gatehouse. Each tower
 * also has a door at its foot on the village's side and one onto the walkway on the roof.
 *
 * <p>The towers take the largest odd side (five to nine) that the footprint leaves room for with
 * eaves all round and the passage between them; what is left over is land. Its {@code floors} are
 * the towers' storeys over the walkway; it has no beds.
 */
public final class GatehouseGenerator implements StructureGenerator {

    public static final String TYPE = "gatehouse";
    public static final int VERSION = 1;
    /** The wall's gateway: what the gatehouse leaves open between its towers. */
    public static final int GATE_WIDTH = com.devscafe.citymustgrow.core.defense.Walls.GATE_WIDTH;
    public static final int MIN_SIZE = Towers.MIN_SHAFT + 2;
    /** Two of the widest towers with the passage between them and their eaves. */
    public static final int MAX_SIZE = 2 * Towers.MAX_SHAFT + GATE_WIDTH + 2;
    public static final int MAX_FLOORS = 2;
    public static final int WALK = Towers.WALK;
    /** The level of the walkway on the roof over the passage, where one stands. */
    public static final int WALKWAY = WALK + Towers.STOREY;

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

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a gatehouse of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_FLOORS || recipe.beds() != 0) {
            return new Outcome.Inviable(Phase.PROGRAM, "a gatehouse has 1 to " + MAX_FLOORS + " floors over its walkway"
                    + " and no beds");
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a gatehouse is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        int side = Math.min(Towers.shaftSide(recipe.width() - 2), Towers.shaftSide((recipe.depth() - GATE_WIDTH - 2) / 2));
        if (side < Towers.MIN_SHAFT) {
            return new Outcome.Inviable(Phase.MASSING, "no room for two towers and the passage in " + recipe.width() + "x"
                    + recipe.depth());
        }
        var tier = Towers.tier(recipe.palette());
        boolean flat = palette.get().flatRoofed();
        var mass = Phase.MASSING.random(recipe.seed());
        boolean wantsTimber = mass.nextInt(2) == 0;
        boolean wantsCrown = mass.nextInt(2) == 0;
        var top = flat ? Towers.Top.FLAT
                : wantsCrown && tier != Palettes.Tier.WOOD ? Towers.Top.CROWNED
                : Towers.Top.EAVES;
        boolean timbered = wantsTimber && top == Towers.Top.EAVES && tier != Palettes.Tier.WOOD;

        int ox = (recipe.width() - side - 2) / 2;
        int oz = (recipe.depth() - (2 * side + GATE_WIDTH + 2)) / 2;
        var north = new Towers.Shaft(ox + 1, oz + 1, ox + side, oz + side);
        int pass = north.z1() + 1;
        int passEnd = pass + GATE_WIDTH - 1;
        var south = new Towers.Shaft(ox + 1, passEnd + 1, ox + side, passEnd + side);
        int wall = north.midX();
        int field = north.x0();
        int town = north.x1();
        // The walk storey, the walkway storey, then the floors asked for over it.
        int topDeck = Towers.STOREY * (1 + recipe.floors());
        int wallTop = Towers.wallTop(topDeck);
        int height = wallTop + Towers.topHeight(north, top) + 1;
        var grid = new Grid(recipe.width(), height, recipe.depth());

        var stuff = Towers.wallStuff(tier);
        Towers.stub(grid, wall, 0, north.z0() - 1, stuff);
        Towers.stub(grid, wall, south.z1() + 1, recipe.depth() - 1, stuff);
        Towers.shell(grid, north, topDeck, tier, timbered);
        Towers.shell(grid, south, topDeck, tier, timbered);
        passage(grid, pass, passEnd, field, town, tier, topDeck, timbered);

        var anchors = new ArrayList<Anchor>();
        anchors.add(Towers.door(grid, town, 1, north.midZ(), Facing.EAST));
        anchors.add(Towers.door(grid, town, 1, south.midZ(), Facing.EAST));
        anchors.add(Towers.door(grid, wall, WALK, north.z0(), Facing.NORTH));
        anchors.add(Towers.door(grid, wall, WALK, south.z1(), Facing.SOUTH));
        anchors.add(Towers.door(grid, wall, WALKWAY, north.z1(), Facing.SOUTH));
        anchors.add(Towers.door(grid, wall, WALKWAY, south.z0(), Facing.NORTH));
        // The room over the passage opens into each tower at the walk's level.
        for (int y = WALK; y <= WALK + 1; y++) {
            grid.set(wall, y, north.z1(), Role.CLEAR);
            grid.set(wall, y, south.z0(), Role.CLEAR);
        }
        // On the ground the towers look out over the field and into the passage, where whoever comes in comes in.
        Towers.slits(grid, north, topDeck, List.of(Facing.WEST, Facing.SOUTH));
        Towers.slits(grid, south, topDeck, List.of(Facing.WEST, Facing.NORTH));

        var stairs = Phase.STAIRS.random(recipe.seed());
        for (var tower : List.of(north, south)) {
            boolean isNorth = tower == north;
            int farInside = isNorth ? tower.z0() + 1 : tower.z1() - 1;
            int nearInside = isNorth ? tower.z1() - 1 : tower.z0() + 1;
            var from = new int[] {town - 1, 1, tower.midZ()};
            var landings = List.of(new int[] {wall, WALK, farInside}, new int[] {wall, WALK, nearInside},
                    new int[] {wall, WALKWAY, nearInside});
            var helix = Towers.helix(grid, tower, topDeck, from, landings, stairs);
            if (helix.isEmpty()) {
                return new Outcome.Inviable(Phase.STAIRS, "no stair reaches every door");
            }
            Towers.stairs(grid, tower, helix.get(), topDeck);
            anchors.addAll(Towers.lights(grid, tower, topDeck));
        }
        int roomLight = field + 2;
        grid.set(roomLight, WALK, pass + 1, Role.LIGHT);
        anchors.add(new Anchor(Anchor.Kind.LIGHT, roomLight, WALK, pass + 1, Facing.NORTH));

        var trim = Phase.TRIM.random(recipe.seed());
        boolean alternate = trim.nextInt(2) == 0;
        boolean finial = trim.nextInt(4) != 0;
        // The gate's leaves, swung back against the towers' field faces beside the way in; lamps at the town's end.
        for (int z : new int[] {pass - 1, pass - 2, passEnd + 1, passEnd + 2}) {
            grid.set(field - 1, 1, z, Role.GATE, Facing.EAST);
        }
        Towers.lamp(grid, town + 1, pass - 1);
        Towers.lamp(grid, town + 1, passEnd + 1);
        for (var tower : List.of(north, south)) {
            Towers.batter(grid, tower, List.of(new int[] {town + 1, tower.midZ()}));
            // No corbels under the eaves over the walkway, nor over the walk by the doors: they would be in the way of the head.
            var away = tower == north ? Facing.NORTH : Facing.SOUTH;
            var walk = List.of(new int[] {wall, tower.z0() - 1}, new int[] {wall, tower.z1() + 1});
            Towers.top(grid, tower, wallTop, top, finial, alternate, walk, List.of(Facing.WEST, Facing.EAST, away));
            Towers.ground(grid, tower);
        }

        var plan = new StructurePlan(recipe, grid, Facing.WEST, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    /**
     * The passage and what is over it: paving the whole length of the grid, clear three high; an
     * arch at each end (dressed voussoirs over corbels that round its corners), the one to the
     * field set back a cell between the towers; over it the room the walk goes through, walled with
     * a slit to the field and to the village; on its roof the walkway behind a parapet of merlons,
     * which over the field stands on corbels out over the set-back arch: a machicolation, from
     * which whoever is at the gate can be reached.
     */
    private static void passage(Grid grid, int pass, int passEnd, int field, int town, Palettes.Tier tier, int topDeck,
                                boolean timbered) {
        int deck = Towers.STOREY;
        int roof = 2 * Towers.STOREY;
        int front = field + 1;
        for (int z = pass; z <= passEnd; z++) {
            boolean edge = z == pass || z == passEnd;
            for (int x = 0; x < grid.width(); x++) {
                grid.set(x, 0, z, Role.PAVING);
                for (int y = 1; y < deck; y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
            }
            for (int x : new int[] {front, town}) {
                if (edge) {
                    grid.set(x, deck - 1, z, Role.CORBEL, z == pass ? Facing.NORTH : Facing.SOUTH);
                }
                grid.set(x, deck, z, Role.DRESSED);
                for (int y = deck + 1; y < roof; y++) {
                    boolean slit = z == pass + 1 && y >= deck + 2;
                    grid.set(x, y, z, slit ? Role.WINDOW : Towers.face(tier, y, topDeck, timbered, false),
                            x == front ? Facing.WEST : Facing.EAST);
                }
            }
            for (int x = front + 1; x < town; x++) {
                grid.set(x, deck, z, Role.FLOOR);
                for (int y = deck + 1; y < roof; y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
            }
            for (int x = front; x < town; x++) {
                grid.set(x, roof, z, Role.FLOOR);
                grid.set(x, roof + 1, z, Role.CLEAR);
                grid.set(x, roof + 2, z, Role.CLEAR);
            }
            grid.set(town, roof, z, Role.MASONRY);
            // The parapets: over the field on corbels out over the arch; over the village on the wall's head.
            grid.set(field, roof, z, Role.CORBEL, Facing.EAST);
            for (int x : new int[] {field, town}) {
                grid.set(x, roof + 1, z, Role.MASONRY);
                grid.set(x, roof + 2, z, edge ? Role.MASONRY : Role.PARAPET);
            }
            if (!edge) {
                grid.set(field, roof + 3, z, Role.LANTERN);
                grid.set(town, roof + 3, z, Role.LANTERN);
            }
        }
    }
}
