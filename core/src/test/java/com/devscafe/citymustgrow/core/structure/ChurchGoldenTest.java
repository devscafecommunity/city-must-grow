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
 * Churches kept as text, slice by slice, as {@link HouseGoldenTest} keeps houses: a difference is a
 * change of the generator's output, and either it was not meant or {@link ChurchGenerator#VERSION}
 * goes up and the slices are written anew with
 * {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*ChurchGoldenTest'}.
 */
class ChurchGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("church", 1, 7, 11, 1, 0, "oak", 1L),
                new StructureRecipe("church", 1, 11, 17, 1, 0, "spruce_stone", 12L),
                new StructureRecipe("church", 1, 15, 19, 2, 0, "oak", 4L),
                new StructureRecipe("church", 1, 21, 29, 3, 0, "oak_brick", 9L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_church_it_always_gave(StructureRecipe recipe) throws IOException {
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
