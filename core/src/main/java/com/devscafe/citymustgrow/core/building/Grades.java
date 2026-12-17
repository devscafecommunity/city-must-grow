package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;

/**
 * The grades of a building: a building {@code <family>_<n>} is the {@code n}th grade of
 * {@code <family>}, which is its first (a forge, {@code forge_2}, {@code forge_3}). A building of a
 * grade is one of every grade under it too: a village with a forge of the third grade has a forge.
 * A building with no grade in its name is its own family's first.
 */
public final class Grades {

    private Grades() {
    }

    /** The family the building is a grade of. */
    public static ResourceId family(ResourceId building) {
        int cut = building.path().lastIndexOf('_');
        return cut > 0 && grade(building) > 1 ? ResourceId.of(building.namespace(), building.path().substring(0, cut)) : building;
    }

    /** The building's grade: 1 for its family's first. */
    public static int grade(ResourceId building) {
        int cut = building.path().lastIndexOf('_');
        if (cut <= 0 || cut == building.path().length() - 1) {
            return 1;
        }
        var digits = building.path().substring(cut + 1);
        if (!digits.chars().allMatch(Character::isDigit) || digits.length() > 2 || digits.startsWith("0")) {
            return 1;
        }
        return Math.max(1, Integer.parseInt(digits));
    }

    /** The {@code grade}th grade of the family: the family itself for the first. */
    public static ResourceId of(ResourceId family, int grade) {
        return grade <= 1 ? family : ResourceId.of(family.namespace(), family.path() + "_" + grade);
    }

    /** Whether a {@code building} counts as an {@code asked}: of its family, and of its grade or higher. */
    public static boolean counts(ResourceId building, ResourceId asked) {
        return building.equals(asked) || family(building).equals(family(asked)) && grade(building) >= grade(asked);
    }
}
