package com.devscafe.citymustgrow.core.structure;

/**
 * One kind of generated structure. {@link #generate} is a pure function of the recipe: the same
 * recipe gives the same plan, on any machine, for as long as {@link #version} stays. A change to
 * what it gives takes a new version.
 */
public interface StructureGenerator {

    String type();

    int version();

    /** The smallest and the largest side it builds, walls and eaves included. */
    int minSize();

    int maxSize();

    Outcome generate(StructureRecipe recipe);
}
