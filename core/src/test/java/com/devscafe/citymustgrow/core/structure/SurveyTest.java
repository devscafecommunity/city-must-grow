package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SurveyTest {

    /** The report every test run leaves behind, to read how the generator stands. */
    private static final Path REPORT = Path.of("build", "reports", "structure", "survey.txt");

    private static List<StructureRecipe> houses(int floors, int beds, int from, int seeds) {
        var recipes = new ArrayList<StructureRecipe>();
        for (int width = from; width <= HouseGenerator.MAX_SIZE; width++) {
            for (int depth = from; depth <= HouseGenerator.MAX_SIZE; depth++) {
                recipes.addAll(Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, width, depth, floors, beds,
                        Palettes.DEFAULT, seeds));
            }
        }
        return recipes;
    }

    /**
     * The ratchet: every size of house, of three shapes, six seeds each. Each refinement holds for
     * all of them, all of them come out, and nearly all differ. A change to the generator that
     * loses any of that fails here, and the report says by which recipes.
     */
    @Test
    void the_houses_of_every_size_hold_every_refinement_and_the_report_is_left_to_read() throws IOException {
        var lines = new ArrayList<String>();
        var surveys = new ArrayList<Survey>();
        for (var shape : List.of(new int[] {1, 1, HouseGenerator.MIN_SLOPED}, new int[] {1, 3, 9}, new int[] {2, 4, 10})) {
            var survey = Survey.of(houses(shape[0], shape[1], shape[2], 6), Refinements.HOUSE);
            surveys.add(survey);
            lines.add("houses of %d floor(s) and %d bed(s), %d a side and up".formatted(shape[0], shape[1], shape[2]));
            lines.addAll(survey.report());
            lines.add("");
        }
        Files.createDirectories(REPORT.getParent());
        Files.write(REPORT, lines);

        for (var survey : surveys) {
            assertThat(survey.broken()).as(String.join("\n", survey.report())).isEmpty();
            assertThat(survey.builtShare()).isEqualTo(1.0);
            assertThat((double) survey.different() / survey.built()).isGreaterThanOrEqualTo(0.9);
        }
    }

    @Test
    void recipes_that_give_nothing_are_counted_by_why() {
        // Six beds do not fit a house of seven a side, and what is no house is no house.
        var cramped = Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, 7, 7, 1, 6, Palettes.DEFAULT, 4);
        var foreign = Survey.recipes("tower", 1, 5, 5, 1, 1, Palettes.DEFAULT, 2);
        var sound = Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, 9, 9, 1, 1, Palettes.DEFAULT, 3);
        var all = new ArrayList<>(cramped);
        all.addAll(foreign);
        all.addAll(sound);

        var survey = Survey.of(all, Refinements.HOUSE);

        assertThat(survey.asked()).isEqualTo(9);
        assertThat(survey.built()).isEqualTo(3);
        assertThat(survey.inviable()).containsEntry("INTERIOR: no place for 6 beds", 4)
                .containsEntry("PROGRAM: no generator for tower", 2);
        assertThat(survey.report().getFirst()).isEqualTo("9 recipes, 3 built (33.33%), 3 different");
        assertThat(survey.report()).contains("  gave nothing, INTERIOR: no place for 6 beds: 4");
    }

    @Test
    void a_broken_refinement_names_the_recipes_that_broke_it() {
        var recipes = Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, 9, 9, 1, 1, Palettes.DEFAULT, 8);
        var greenhouse = new Refinement("greenhouse", Measures.WINDOW_SHARE, 0.9, 1, "all glass");

        var survey = Survey.of(recipes, List.of(greenhouse, new Refinement("a_light", Measures.LIGHTS, 1, Double.MAX_VALUE, "")));

        assertThat(survey.broken()).hasSize(1);
        var broken = survey.broken().getFirst();
        assertThat(broken.rule()).isEqualTo(greenhouse);
        assertThat(broken.count()).isEqualTo(8);
        assertThat(broken.examples()).hasSize(Survey.EXAMPLES).startsWith(recipes.getFirst().id());
        assertThat(survey.report().getLast()).startsWith("  greenhouse broken by 8 (window_share 0.90 to 1; all glass): ");
    }

    @Test
    void a_measure_is_spread_from_its_lowest_to_its_highest_with_the_recipes_at_both_ends() {
        var small = Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, 7, 7, 1, 1, Palettes.DEFAULT, 5);
        var large = Survey.recipes(HouseGenerator.TYPE, HouseGenerator.VERSION, 15, 15, 1, 1, Palettes.DEFAULT, 5);
        var all = new ArrayList<>(small);
        all.addAll(large);

        var survey = Survey.of(all, List.of());
        var footprint = survey.measures().get(Measures.FOOTPRINT);

        assertThat(footprint.min()).isEqualTo(49);
        assertThat(footprint.max()).isEqualTo(225);
        assertThat(footprint.lowest()).isEqualTo(small.getFirst().id());
        assertThat(footprint.highest().path()).contains("15x15");
        assertThat(footprint.low()).isEqualTo(49);
        assertThat(footprint.high()).isEqualTo(225);
        // The same recipes, the same survey.
        assertThat(Survey.of(all, List.of())).isEqualTo(survey);
        assertThat(Survey.of(List.of(), Refinements.HOUSE).report()).startsWith("0 recipes, 0 built (0%), 0 different");
    }
}
