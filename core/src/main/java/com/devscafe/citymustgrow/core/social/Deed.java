package com.devscafe.citymustgrow.core.social;

/**
 * What a player did that the village's people remember (decision conversas-e-relacoes): to the
 * person, to their family (kin, as the census knows them), to everyone else of the village.
 */
public enum Deed {
    /** Struck one of the village's people. */
    HURT(-15, -7, 0),
    /** Killed one of the village's people. */
    KILLED(0, -40, -10),
    /** Did a favour asked of them. */
    FAVOUR_DONE(Deed.FAVOUR, 0, 0);

    /** What a favour done is worth to whoever asked it. */
    public static final int FAVOUR = 12;

    private final int toPerson;
    private final int toKin;
    private final int toVillage;

    Deed(int toPerson, int toKin, int toVillage) {
        this.toPerson = toPerson;
        this.toKin = toKin;
        this.toVillage = toVillage;
    }

    public int toPerson() {
        return toPerson;
    }

    public int toKin() {
        return toKin;
    }

    public int toVillage() {
        return toVillage;
    }
}
