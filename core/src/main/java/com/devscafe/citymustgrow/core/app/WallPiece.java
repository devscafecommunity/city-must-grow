package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.structure.GatehouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.WallTowerGenerator;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A tower or a gatehouse standing across the village's wall ({@link WallPieces}): what the
 * generator draws ({@code recipe}), where the wall's line runs through its middle ({@code center},
 * y 0), which way it is turned and the floor it stands on (the first free block over its ground,
 * as a wall column's).
 *
 * <p>The generators draw these pieces with the wall running north to south through their middle
 * column and the village to the east. {@code rotation} is the clockwise quarter turns that put
 * them on the ring ({@link com.devscafe.citymustgrow.core.building.Orientation}): 0 with the
 * village to the east, 1 to the south, 2 to the west, 3 to the north; so the wall runs along z
 * for 0 and 2, along x for 1 and 3. Both sides of a piece are odd, so its middle stays its middle
 * however it is turned.
 */
public record WallPiece(Kind kind, StructureRecipe recipe, Position center, int rotation, int floor) {

    /** What stands across the wall. */
    public enum Kind {
        /** A {@link WallTowerGenerator wall tower} on a stretch of wall. */
        TOWER(WallTowerGenerator.TYPE),
        /** A {@link GatehouseGenerator gatehouse} over one of the wall's gateways. */
        GATEHOUSE(GatehouseGenerator.TYPE);

        private final String type;

        Kind(String type) {
            this.type = type;
        }

        /** The generator's type. */
        public String type() {
            return type;
        }

        /** The kind a generator's type stands for. */
        public static Optional<Kind> of(String type) {
            for (var kind : values()) {
                if (kind.type.equals(type)) {
                    return Optional.of(kind);
                }
            }
            return Optional.empty();
        }
    }

    public WallPiece {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(recipe, "recipe");
        Objects.requireNonNull(center, "center");
        if (!recipe.type().equals(kind.type())) {
            throw new IllegalArgumentException("a " + kind + " is drawn by " + kind.type() + ", not " + recipe.type());
        }
        if (recipe.width() % 2 == 0 || recipe.depth() % 2 == 0) {
            throw new IllegalArgumentException("a piece of the wall has odd sides: " + recipe.width() + "x" + recipe.depth());
        }
        center = new Position(center.x(), 0, center.z());
        rotation = Math.floorMod(rotation, 4);
    }

    /** A piece read back (a saved one): its kind from its recipe's type; empty for a recipe of no piece. */
    public static Optional<WallPiece> of(StructureRecipe recipe, Position center, int rotation, int floor) {
        return Kind.of(recipe.type()).map(kind -> new WallPiece(kind, recipe, center, rotation, floor));
    }

    /** Whether the wall runs along z through it (north to south), as the generator draws it. */
    public boolean alongZ() {
        return rotation % 2 == 0;
    }

    /** How far the piece reaches along the wall either side of its middle. */
    public int halfAlong() {
        return (recipe.depth() - 1) / 2;
    }

    /** How far the piece reaches across the wall either side of the wall's line. */
    public int halfAcross() {
        return (recipe.width() - 1) / 2;
    }

    /** One step along the wall, from the piece's middle. */
    public Position along() {
        return alongZ() ? new Position(0, 0, 1) : new Position(1, 0, 0);
    }

    /** One step across the wall, towards the village. */
    public Position inward() {
        return switch (rotation) {
            case 0 -> new Position(1, 0, 0);
            case 1 -> new Position(0, 0, 1);
            case 2 -> new Position(-1, 0, 0);
            default -> new Position(0, 0, -1);
        };
    }

    /** Its blueprint's lot: the box the piece fills in the world, its origin's y the ground's (a floor below {@link #floor}). */
    public Lot lot() {
        int wide = alongZ() ? recipe.width() : recipe.depth();
        int deep = alongZ() ? recipe.depth() : recipe.width();
        return new Lot(recipe.id(), new Position(center.x() - (wide - 1) / 2, floor - 1, center.z() - (deep - 1) / 2), wide, deep);
    }

    /** The columns of the ring the piece takes the place of, its whole length along the wall's line (y 0). */
    public List<Position> line() {
        var line = new ArrayList<Position>();
        var step = along();
        for (int k = -halfAlong(); k <= halfAlong(); k++) {
            line.add(new Position(center.x() + step.x() * k, 0, center.z() + step.z() * k));
        }
        return List.copyOf(line);
    }

    /**
     * The columns of the gateway a gatehouse keeps open ({@link Walls#GATE_WIDTH} along the line,
     * across the whole piece), where the village's ways run through; none for a tower.
     */
    public List<Position> passage() {
        if (kind != Kind.GATEHOUSE) {
            return List.of();
        }
        var cells = new ArrayList<Position>();
        var step = along();
        var in = inward();
        for (int k = -(Walls.GATE_WIDTH / 2); k <= Walls.GATE_WIDTH / 2; k++) {
            for (int a = -halfAcross(); a <= halfAcross(); a++) {
                cells.add(new Position(center.x() + step.x() * k + in.x() * a, 0, center.z() + step.z() * k + in.z() * a));
            }
        }
        return List.copyOf(cells);
    }

    /** Whether the column {@code (x, z)} is under the piece. */
    public boolean covers(int x, int z) {
        return covers(x, z, 0);
    }

    /** Whether the column {@code (x, z)} is under the piece or within {@code margin} of it. */
    public boolean covers(int x, int z, int margin) {
        var lot = lot();
        return x >= lot.origin().x() - margin && x <= lot.maxX() + margin
                && z >= lot.origin().z() - margin && z <= lot.maxZ() + margin;
    }

    /** Every column under the piece (y 0), by rows. */
    public List<Position> footprint() {
        var lot = lot();
        var cells = new ArrayList<Position>();
        for (int z = lot.origin().z(); z <= lot.maxZ(); z++) {
            for (int x = lot.origin().x(); x <= lot.maxX(); x++) {
                cells.add(new Position(x, 0, z));
            }
        }
        return List.copyOf(cells);
    }

    /**
     * Where whoever raises the piece stands: on the village's side, just past its foot, in front
     * of the door at its foot ({@code y} the floor of the wall's line).
     */
    public Position foot() {
        var in = inward();
        int out = halfAcross() + 1;
        return new Position(center.x() + in.x() * out, floor, center.z() + in.z() * out);
    }
}
