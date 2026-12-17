package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * A tower astride the village's wall: a square shaft wider than the wall, standing one to three
 * storeys over its rampart, with a door onto the wall's walk on each side the wall comes from, a
 * door at its foot on the village's side, a stair winding up inside from the ground past the walk
 * to its top storey, arrow slits, a battered foot, and a hipped roof overhanging it on corbels
 * (or a crown of merlons, in a palette that builds flat).
 *
 * <p>It is drawn with the wall running north to south (along z) through its middle column: the
 * recipe's width is across the wall, its depth along it, the field to the west and the village to
 * the east ({@link StructurePlan#front} is east, where its foot's door is). Its storeys are as tall
 * as the rampart, so the floor of the first one up is the walk's: the doors onto the walk are
 * {@link Anchor.Kind#ENTRANCE} anchors at {@link #WALK}, facing north and south, and a stub of the
 * wall {@link Towers#RAMPART} high runs from each of them to the edge of the grid, where the
 * village's own wall takes over ({@link #walkDoors}). The shaft takes the largest odd side the
 * footprint leaves room for with a cell of eaves all round; what is left over is land.
 *
 * <p>Its {@code floors} are the storeys over the rampart; it has no beds. The palette's tier says
 * what it is built of: in a hamlet's, planks and logs on a stone foot; in a village's, masonry
 * quoined in dressed stone, maybe with a timbered top storey; in a town's, brick over a stone foot.
 */
public final class WallTowerGenerator implements StructureGenerator {

    public static final String TYPE = "wall_tower";
    public static final int VERSION = 1;
    /** A shaft of five with its eaves. */
    public static final int MIN_SIZE = Towers.MIN_SHAFT + 2;
    public static final int MAX_SIZE = Towers.MAX_SHAFT + 2;
    public static final int MAX_FLOORS = 3;
    /** The level of the wall's walk, and of the doors onto it. */
    public static final int WALK = Towers.WALK;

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

    /** The doors of a plan of the wall's that open onto its walk: where the wall's walk comes in. */
    public static List<Anchor> walkDoors(StructurePlan plan) {
        return plan.anchors(Anchor.Kind.ENTRANCE).stream()
                .filter(door -> door.y() == WALK && door.facing().dx() == 0)
                .filter(door -> {
                    int z = door.z() + door.facing().dz();
                    return plan.grid().role(door.x(), WALK - 1, z) != Role.OUTSIDE
                            && plan.grid().role(door.x(), WALK - 1, z).solid();
                })
                .toList();
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a wall tower of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > MAX_FLOORS || recipe.beds() != 0) {
            return new Outcome.Inviable(Phase.PROGRAM, "a wall tower has 1 to " + MAX_FLOORS + " floors over the rampart"
                    + " and no beds");
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a wall tower is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        var tier = Towers.tier(recipe.palette());
        boolean flat = palette.get().flatRoofed();
        var mass = Phase.MASSING.random(recipe.seed());
        // Drawn whatever the tier, so the seed decides the same of the rest in every palette.
        boolean wantsTimber = mass.nextInt(2) == 0;
        boolean wantsCrown = mass.nextInt(2) == 0;
        // A hamlet's timber tower ends in eaves; a village's stone one in eaves or in a crown round a spire.
        var top = flat ? Towers.Top.FLAT
                : wantsCrown && tier != Palettes.Tier.WOOD ? Towers.Top.CROWNED
                : Towers.Top.EAVES;
        boolean timbered = wantsTimber && top == Towers.Top.EAVES && tier != Palettes.Tier.WOOD && recipe.floors() >= 2;

        int sideX = Towers.shaftSide(recipe.width() - 2);
        int sideZ = Towers.shaftSide(recipe.depth() - 2);
        int ox = (recipe.width() - sideX - 2) / 2;
        int oz = (recipe.depth() - sideZ - 2) / 2;
        var shaft = new Towers.Shaft(ox + 1, oz + 1, ox + sideX, oz + sideZ);
        int topDeck = Towers.STOREY * recipe.floors();
        int wallTop = Towers.wallTop(topDeck);
        int height = wallTop + Towers.topHeight(shaft, top) + 1;
        var grid = new Grid(recipe.width(), height, recipe.depth());

        int wall = shaft.midX();
        Towers.stub(grid, wall, 0, shaft.z0() - 1, Towers.wallStuff(tier));
        Towers.stub(grid, wall, shaft.z1() + 1, recipe.depth() - 1, Towers.wallStuff(tier));
        Towers.shell(grid, shaft, topDeck, tier, timbered);
        var anchors = new ArrayList<Anchor>();
        anchors.add(Towers.door(grid, shaft.x1(), 1, shaft.midZ(), Facing.EAST));
        anchors.add(Towers.door(grid, wall, WALK, shaft.z0(), Facing.NORTH));
        anchors.add(Towers.door(grid, wall, WALK, shaft.z1(), Facing.SOUTH));
        Towers.slits(grid, shaft, topDeck, List.of(Facing.WEST));

        var from = new int[] {shaft.x1() - 1, 1, shaft.midZ()};
        var landings = List.of(new int[] {wall, WALK, shaft.z0() + 1}, new int[] {wall, WALK, shaft.z1() - 1});
        var helix = Towers.helix(grid, shaft, topDeck, from, landings, Phase.STAIRS.random(recipe.seed()));
        if (helix.isEmpty()) {
            return new Outcome.Inviable(Phase.STAIRS, "no stair reaches every door");
        }
        Towers.stairs(grid, shaft, helix.get(), topDeck);
        anchors.addAll(Towers.lights(grid, shaft, topDeck));

        var trim = Phase.TRIM.random(recipe.seed());
        boolean alternate = trim.nextInt(2) == 0;
        boolean finial = trim.nextInt(4) != 0;
        // Lamps either side of the door at the foot; the walk beside the doors up the tower is kept free.
        Towers.lamp(grid, shaft.x1() + 1, shaft.midZ() - 1);
        Towers.lamp(grid, shaft.x1() + 1, shaft.midZ() + 1);
        var doorstep = new int[] {shaft.x1() + 1, shaft.midZ()};
        Towers.batter(grid, shaft, List.of(doorstep));
        var walk = List.of(new int[] {wall, shaft.z0() - 1}, new int[] {wall, shaft.z1() + 1});
        Towers.top(grid, shaft, wallTop, top, finial, alternate, walk, List.of(Facing.values()));
        Towers.ground(grid, shaft);

        var plan = new StructurePlan(recipe, grid, Facing.EAST, anchors);
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }
}
