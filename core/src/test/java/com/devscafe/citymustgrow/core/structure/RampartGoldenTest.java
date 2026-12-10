package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The wall's towers and gatehouses kept as text, slice by slice, as {@link HouseGoldenTest} keeps
 * houses: a difference is a change of a generator's output, which either was not meant or takes a
 * new version (and the slices written anew with
 * {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*RampartGoldenTest'}).
 */
class RampartGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                Ramparts.tower(7, 7, 1, "oak", 1L),
                Ramparts.tower(9, 9, 2, "oak_stone", 3L),
                Ramparts.tower(11, 9, 3, "spruce_brick", 4L),
                Ramparts.tower(9, 9, 2, "sandstone", 4L),
                Ramparts.gatehouse(7, 15, 1, "oak", 5L),
                Ramparts.gatehouse(9, 19, 1, "oak_stone", 7L),
                Ramparts.gatehouse(11, 23, 2, "dark_oak_brick", 8L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_structure_it_always_gave(StructureRecipe recipe) throws IOException {
        var plan = Ramparts.plan(recipe);
        var text = recipe.id() + "\nfront " + plan.front() + "\n" + plan.grid().render();
        var file = GOLDEN.resolve(recipe.id().path().replace('/', '_') + ".txt");
        if (System.getenv("GOLDEN_UPDATE") != null) {
            Files.createDirectories(GOLDEN);
            Files.writeString(file, text, StandardCharsets.UTF_8);
        }

        assertThat(file).exists();
        assertThat(text).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }
}
