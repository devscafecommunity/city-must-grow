package com.devscafe.citymustgrow.core.structure;

/**
 * How finely a road is dressed: what its way is made of, what runs along its sides and how often a
 * lamp stands by it. The grade gives the shape and the roles; the palette gives the blocks, so a
 * cobbled road is of cobbles in a stone palette and of stone bricks in a brick one.
 */
public enum RoadGrade {
    /**
     * A track: beaten earth ({@link Role#TRACK}) between edges where the grass gives way to the path
     * here and there, as wheels and feet wear it. No lamps.
     */
    TRACK(1, 0, Role.RAIL),
    /**
     * A cobbled road: paving ({@link Role#PAVING}) between curbs of masonry topped with a slab, half
     * a block above the way. A lamp on a wooden post now and then.
     */
    COBBLED(1, 16, Role.RAIL),
    /**
     * An avenue: paving, a gutter half a block down on each side, then a curb of dressed stone
     * level with the way, with lamps on stone posts at a close beat, one side then the other.
     */
    AVENUE(2, 10, Role.PARAPET);

    private final int bands;
    private final int lampEvery;
    private final Role lampPost;

    RoadGrade(int bands, int lampEvery, Role lampPost) {
        this.bands = bands;
        this.lampEvery = lampEvery;
        this.lampPost = lampPost;
    }

    /** The grade a road of a village of this palette tier is dressed in. */
    public static RoadGrade of(Palettes.Tier tier) {
        return switch (tier) {
            case WOOD -> TRACK;
            case STONE -> COBBLED;
            case BRICK -> AVENUE;
        };
    }

    /** How many bands of edging run along each side of the way, outside its width. */
    public int bands() {
        return bands;
    }

    /** Blocks along the road between two lamps, by default; 0 for none. */
    public int lampEvery() {
        return lampEvery;
    }

    /** What a lamp's post is made of. */
    public Role lampPost() {
        return lampPost;
    }
}
