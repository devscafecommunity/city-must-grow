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
    // What the larger structures are built of (towers, halls, churches, walls, bridges): one role per
    // part, the palette's tier choosing the stone, so a village's level shows in all it raises.
    /** The body of masonry: walls of stone, piers, the shaft of a tower. */
    MASONRY('m', Matter.SOLID),
    /** Dressed stone against the masonry: quoins at the corners, string courses, the frames of openings. */
    DRESSED('M', Matter.SOLID),
    /** A stone step; its facing is the way up (a buttress's slope, a stone roof, an outside stair). */
    MASONRY_STAIR('s', Matter.SOLID),
    /** A stone step upside down, jutting out of a wall: a corbel; its facing is the way back into the wall. */
    CORBEL('c', Matter.SOLID),
    /** A stone slab, on the lower half of its cell: a coping, a step of a walk. */
    MASONRY_SLAB('t', Matter.SOLID),
    /** A stone wall-post: the parapet between merlons, a balustrade, a pinnacle. */
    PARAPET('w', Matter.SOLID),
    /** Coloured glass, for a church's windows; its facing is the way it looks out. */
    STAINED('g', Matter.SOLID),
    /** A gate one opens, in a fence or a gateway; its facing is the way through. */
    GATE('q', Matter.DOOR),
    /** A lantern standing on what is under it. */
    LANTERN('L', Matter.OPEN),
    /**
     * A barrel: the fisher's workstation, and nothing else (it is a villager's job site: stores are
     * {@link #CRATE}s and {@link #KEG}s, which no villager takes for work).
     */
    BARREL('z', Matter.FURNITURE),
    /** A bale of hay: fodder stacked in a store or a stable. */
    HAY('y', Matter.SOLID),
    /** A bell, hung in a tower or standing on its frame. */
    BELL('Q', Matter.FURNITURE),
    /** The paving of a yard, a road or a bridge's deck, in place of the land's top block. */
    PAVING('n', Matter.SOLID),
    /** A whole block of the roof's own material, where a roof rises steeper than its steps: a spire's courses. */
    SHINGLE('R', Matter.SOLID),
    /** A trapdoor lying shut in a floor over the head of a stair; its facing is the way up the stair. */
    HATCH('H', Matter.DOOR),
    /** Stone weathered by the water: mossy at a bridge's waterline, here and there above it. */
    WEATHERED('x', Matter.SOLID),
    /** Beaten earth: the top of a track or a footpath, the land itself trodden bare, in place of the land's top block. */
    TRACK('e', Matter.SOLID),
    /** A step of the stairs inside; its facing is the way up. */
    STEP('/', Matter.SOLID),
    /** The door's halves; their facing is the way in. */
    DOOR_LOWER('D', Matter.DOOR),
    DOOR_UPPER('d', Matter.DOOR),
    /** The bed's halves; their facing goes from the foot to the head. */
    BED_HEAD('B', Matter.FURNITURE),
    BED_FOOT('b', Matter.FURNITURE),
    /** A light standing on the floor: it takes no room. */
    LIGHT('*', Matter.OPEN),
    // What a village's own farms, wells and markets are made of.
    /** Tilled soil, in place of the land's top block: what a field's crops grow on. */
    FARMLAND('F', Matter.SOLID),
    /** A source of water, in place of the land's top block: a field's channel, a well's shaft. */
    WATER('O', Matter.OPEN),
    /** A crop sown on the farmland under it. */
    CROP('i', Matter.OPEN),
    /** A composter, at the corner of a field. */
    COMPOSTER('o', Matter.FURNITURE),
    /** The cloth stretched over a market stall, and its other colour in the stripes. */
    CANOPY('u', Matter.SOLID),
    STRIPE('U', Matter.SOLID),
    // What a workshop is worked at: each trade's workstation (the vanilla ones are its job site), and
    // what stands about its yard.
    FLETCHING_TABLE('1', Matter.FURNITURE),
    SMITHING_TABLE('2', Matter.FURNITURE),
    /** A blast furnace, a smoker, a furnace, a loom, a stonecutter, a grindstone: their facing is the way they look. */
    BLAST_FURNACE('3', Matter.FURNITURE),
    GRINDSTONE('4', Matter.FURNITURE),
    SMOKER('5', Matter.FURNITURE),
    CAULDRON('6', Matter.FURNITURE),
    STONECUTTER('7', Matter.FURNITURE),
    LOOM('8', Matter.FURNITURE),
    /** The builder's table: where the village's builder keeps its works. */
    BUILDERS_TABLE('9', Matter.FURNITURE),
    CRAFTING_TABLE('0', Matter.FURNITURE),
    FURNACE('I', Matter.FURNITURE),
    /** An archery target, on the fletcher's yard. */
    TARGET('T', Matter.SOLID),
    /** A log lying on its side, stacked in a yard; its facing is the way it lies. */
    LUMBER('A', Matter.SOLID),
    /** A smith's anvil; its facing is the way its long side runs across. */
    ANVIL('V', Matter.FURNITURE),
    /** A chain hanging from what is over it: a crane's hook, a lamp's. */
    CHAIN('j', Matter.OPEN),
    // The workstations of the mod's own trades (decision oficios-proprios): the mod's blocks, each the
    // job site of one of its professions. Added last: a grid keeps its roles by their order.
    /** The baker's oven ({@code citymustgrow:bakers_oven}). */
    BAKERS_OVEN('E', Matter.FURNITURE),
    /** The innkeeper's cask ({@code citymustgrow:ale_cask}). */
    ALE_CASK('Y', Matter.FURNITURE),
    /** The bard's music stand ({@code citymustgrow:music_stand}). */
    MUSIC_STAND('N', Matter.FURNITURE),
    /** The hunter's rack ({@code citymustgrow:hunters_rack}). */
    HUNTERS_RACK('J', Matter.FURNITURE),
    /** The beekeeper's skep ({@code citymustgrow:bee_skep}). */
    BEE_SKEP('K', Matter.FURNITURE),
    /** The charcoal burner's kiln ({@code citymustgrow:charcoal_kiln}). */
    CHARCOAL_KILN('Z', Matter.FURNITURE),
    /** The horse dealer's saddle rack ({@code citymustgrow:saddle_rack}, decision comercios). */
    SADDLE_RACK('X', Matter.FURNITURE),
    /** The forge's stations of the mod's own (decision forja-e-armas): no job sites, the weaponsmith works at them. */
    SMITHS_FORGE('v', Matter.FURNITURE),
    SMITHS_ANVIL('@', Matter.FURNITURE),
    QUENCH_TUB('&', Matter.FURNITURE),
    GRINDING_WHEEL('%', Matter.FURNITURE),
    ARMOURERS_BENCH('$', Matter.FURNITURE),
    // What furnishes a room ({@link Furnishing}): none is a job site, none a bed. Added last: a grid keeps its
    // roles by their order.
    /** A table: a board on the upper half of its cell, with room for one's knees under it. */
    TABLE('+', Matter.FURNITURE),
    /** A seat: a stool or a bench's end; its facing is the way its back stands, away from the table. */
    SEAT('~', Matter.FURNITURE),
    /** A chest; its facing is the way it opens, into the room. */
    CHEST('[', Matter.FURNITURE),
    /** A rug on the floor: one walks over it. */
    CARPET(':', Matter.OPEN),
    /** The hearth before the chimney: logs laid ready, never left alight beside the house's wood. */
    HEARTH('!', Matter.FURNITURE),
    /** A case of books against a wall. */
    BOOKSHELF(']', Matter.FURNITURE),
    /** A crate of stores, standing in the way: what a storehouse, a garrison, a hall or a stall keeps its goods in. */
    CRATE('{', Matter.FURNITURE),
    /** A keg standing on its end behind a bar. */
    KEG('}', Matter.FURNITURE),
    /** A wall of boards between two rooms of a storey. */
    PARTITION('|', Matter.SOLID),
    /** The halves of a door between two rooms: the air of the house goes through it, as its people do. */
    INNER_DOOR_LOWER(';', Matter.DOOR),
    INNER_DOOR_UPPER('\'', Matter.DOOR),
    /** The stone of a fireplace: the hood over the hearth, against the chimney, and the jambs at its sides. */
    HOOD('`', Matter.SOLID),
    /** A lantern hung from what is over it. */
    LAMP('(', Matter.OPEN),
    /** A shelf hung on a wall, over what stands under it; its facing is the way it looks, into the room. */
    SHELF(')', Matter.FURNITURE),
    /** A plant in a pot, on a table or a chest by a window. */
    POT('?', Matter.OPEN),
    /** A rug of the palette's second and third colours. */
    CARPET_B('"', Matter.OPEN),
    CARPET_C('\\', Matter.OPEN);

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

    /** Whether it goes in once the body stands (a door, a bed, a light, a crop). */
    public boolean detail() {
        return matter == Matter.DOOR || matter == Matter.FURNITURE || this == LIGHT || this == CROP || this == CARPET
                || this == CARPET_B || this == CARPET_C || this == POT;
    }

    /** Whether a detail may stand on it though it is not solid: the top of a table, a chest, a case of books. */
    public boolean carries() {
        return this == TABLE || this == BOOKSHELF || this == CHEST || this == CRATE || this == CRAFTING_TABLE || this == FURNACE;
    }

    static Role of(int ordinal) {
        return VALUES[ordinal];
    }
}
