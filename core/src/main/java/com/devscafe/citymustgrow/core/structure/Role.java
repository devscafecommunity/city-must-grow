package com.devscafe.citymustgrow.core.structure;

/**
 * What a cell of a generated structure is for. The palette turns roles into blocks at the very
 * end; everything before (the checks above all) reasons on roles alone.
 */
public enum Role {
    /** Not the structure's: left as the world has it (the land in the bottom layer, the sky above the roof). */
    OUTSIDE('.', Matter.OPEN),
    /** Kept free: the room inside, the way under the eaves. Whatever grew there is cleared. */
    CLEAR('_', Matter.OPEN),
    /** Land beside the structure, in its bottom layer: made up with soil where it falls short. */
    GROUND(',', Matter.SOLID),
    /** The foot of a wall: it takes the place of the land's top block, like the floor. */
    PLINTH('p', Matter.SOLID),
    FLOOR('f', Matter.SOLID),
    WALL('W', Matter.SOLID),
    /** A corner post. */
    POST('P', Matter.SOLID),
    /** The wall between the eaves and the roof, at the ends of the ridge. */
    GABLE('G', Matter.SOLID),
    /** A step of the roof; its facing is the way up, towards the ridge. */
    ROOF('^', Matter.SOLID),
    RIDGE('=', Matter.SOLID),
    /** A step of a porch's own roof, leaning on the wall; its facing is the way up, towards the wall. */
    AWNING('a', Matter.SOLID),
    /** A window in a wall; its facing is the way it looks out. */
    WINDOW('#', Matter.SOLID),
    /** The band of a wall at the level of an upper floor. */
    BEAM('-', Matter.SOLID),
    /** The first course of a wall, in stone: it keeps the wall's wood off the wet ground. */
    BASE('S', Matter.SOLID),
    /** The stack of a hearth, in a side wall and up through the roof to stand over the ridge. */
    CHIMNEY('C', Matter.SOLID),
    /** A bush against the foot of a wall, in the shelter of the roof's overhang. */
    BUSH('&', Matter.SOLID),
    /** The boards of a porch, laid level with the land in front of the door. */
    DECK('k', Matter.SOLID),
    /** A shutter folded back against the wall beside a window; its facing is the window's, out. */
    SHUTTER('h', Matter.SOLID),
    /** A slab run round the walls at the upper floor, under the overhang: the floor shows outside. */
    LEDGE('l', Matter.SOLID),
    /** The rail round a porch's open sides. */
    RAIL('r', Matter.FURNITURE),
    /** A step of the stairs inside; its facing is the way up. */
    STEP('/', Matter.SOLID),
    /** The door's halves; their facing is the way in. */
    DOOR_LOWER('D', Matter.DOOR),
    DOOR_UPPER('d', Matter.DOOR),
    /** The bed's halves; their facing goes from the foot to the head. */
    BED_HEAD('B', Matter.FURNITURE),
    BED_FOOT('b', Matter.FURNITURE),
    /** A light standing on the floor: it takes no room. */
    LIGHT('*', Matter.OPEN);

    /** How a cell stands in the way: of a walker, of the weather. */
    public enum Matter {
        /** Nothing there to walk into. */
        OPEN,
        /** Full: it carries what is above it and keeps the weather out. */
        SOLID,
        /** Shut to the weather, open to whoever can open it. */
        DOOR,
        /** In the way of a walker, though the air goes round it. */
        FURNITURE
    }

    private static final Role[] VALUES = values();

    private final char symbol;
    private final Matter matter;

    Role(char symbol, Matter matter) {
        this.symbol = symbol;
        this.matter = matter;
    }

    /** Its letter in a text slice. */
    public char symbol() {
        return symbol;
    }

    public Matter matter() {
        return matter;
    }

    public boolean solid() {
        return matter == Matter.SOLID;
    }

    /** Whether the structure puts a block of its palette there. */
    public boolean built() {
        return this != OUTSIDE && this != CLEAR && this != GROUND;
    }

    /** Whether it goes in once the body stands (a door, a bed, a light). */
    public boolean detail() {
        return matter == Matter.DOOR || matter == Matter.FURNITURE || this == LIGHT;
    }

    static Role of(int ordinal) {
        return VALUES[ordinal];
    }
}
