package com.devscafe.citymustgrow.core.structure;

import java.util.Collections;
import java.util.List;

/**
 * The families of workshops a village raises for its trades, each in grades (as many as it has
 * workstations: a family is not held to a number). A workshop is a house of
 * the village's (its craftsman lives where it works) and a work yard before its door, drawn by the
 * kind's {@link WorkshopDesign}. Each grade has one workstation more: the higher the grade, the
 * more craftsmen work there (each workstation is a job site), and in the forge, the farmstead, the
 * inn and the lodge a trade more.
 *
 * <p>Its generator's type is the kind's; a recipe's {@code floors} is the grade.
 */
public enum Workshop {
    /** The builder's workshop: a builder's table more at each grade, a builder more. */
    BUILDERS("builders_workshop", List.of(Role.BUILDERS_TABLE, Role.BUILDERS_TABLE, Role.BUILDERS_TABLE),
            new Designs.Builders()),
    /** The forge: the toolsmith, then the weaponsmith, then the armorer. */
    FORGE("forge", List.of(Role.SMITHING_TABLE, Role.GRINDSTONE, Role.BLAST_FURNACE), new Designs.Forge()),
    /** The fletcher's: a fletching table more at each grade, and its range of targets. */
    FLETCHER("fletcher", List.of(Role.FLETCHING_TABLE, Role.FLETCHING_TABLE, Role.FLETCHING_TABLE), new Designs.Range()),
    /** The mason's yard: a stonecutter more at each grade. */
    MASON("mason", List.of(Role.STONECUTTER, Role.STONECUTTER, Role.STONECUTTER), new Designs.StoneYard()),
    /** The farmstead: the shepherd, then the butcher, then the tanner. */
    FARMSTEAD("farmstead", List.of(Role.LOOM, Role.SMOKER, Role.CAULDRON), new Designs.Farmstead()),
    /** The fisher's: a barrel more at each grade. */
    FISHER("fisher", List.of(Role.BARREL, Role.BARREL, Role.BARREL), new Designs.FishingHut()),
    /** The inn (the mod's own trades): the baker, then the innkeeper, then the bard. */
    INN("inn", List.of(Role.BAKERS_OVEN, Role.ALE_CASK, Role.MUSIC_STAND), new Designs.Inn()),
    /** The woodland lodge (the mod's own trades): the hunter, then the beekeeper, then the charcoal burner. */
    LODGE("lodge", List.of(Role.HUNTERS_RACK, Role.BEE_SKEP, Role.CHARCOAL_KILN), new Designs.Lodge()),
    /** The stables (decision comercios): a horse dealer more at each grade, by the paddock. */
    STABLES("stables", List.of(Role.SADDLE_RACK, Role.SADDLE_RACK, Role.SADDLE_RACK), new Designs.Stables());

    private final String type;
    private final List<Role> stations;
    private final WorkshopDesign design;

    Workshop(String type, List<Role> stations, WorkshopDesign design) {
        this.type = type;
        this.stations = stations;
        this.design = design;
    }

    /** Its generator's type, and the id of its first grade's building. */
    public String type() {
        return type;
    }

    /** How many grades the workshop has: one for each of its workstations. */
    public int grades() {
        return stations.size();
    }

    /** The workstations of a workshop of this grade: one for each, the first grade's first. */
    public List<Role> stations(int grade) {
        return Collections.unmodifiableList(stations.subList(0, Math.clamp(grade, 1, grades())));
    }

    public WorkshopDesign design() {
        return design;
    }

    /** The workshop of this generator type, if any. */
    public static java.util.Optional<Workshop> ofType(String type) {
        return java.util.Arrays.stream(values()).filter(kind -> kind.type.equals(type)).findFirst();
    }
}
