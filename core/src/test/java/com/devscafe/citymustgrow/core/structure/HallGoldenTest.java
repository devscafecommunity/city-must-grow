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
 * Seats kept as text, slice by slice, to see what a change to the generator does to them. A
 * difference here is a change of the generator's output: either it was not meant, or
 * {@link HallGenerator#VERSION} goes up and the slices are written anew with
 * {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*HallGoldenTest'}.
 */
class HallGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("hall", 1, 11, 11, 1, 0, "oak", 1L),
                new StructureRecipe("hall", 1, 21, 15, 1, 2, "spruce_stone", 2L),
                new StructureRecipe("hall", 1, 15, 15, 2, 1, "oak", 3L),
                new StructureRecipe("hall", 1, 25, 21, 2, 2, "birch_brick", 4L),
                new StructureRecipe("hall", 1, 23, 23, 3, 1, "oak_stone", 5L),
                new StructureRecipe("hall", 1, 23, 25, 3, 0, "sandstone", 6L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_seat_it_always_gave(StructureRecipe recipe) throws IOException {
        var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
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
