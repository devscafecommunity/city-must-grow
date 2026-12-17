package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Storage;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class StructuresTest {

    private static final long HALF_THE_STORE = Storage.BASE / 2;

    private static Brief house(int min, int max, long bound, long seed) {
        return new Brief(HouseGenerator.TYPE, 1, min, max, min, max, Palettes.DEFAULT, bound, seed);
    }

    @Test
    void a_brief_gets_the_same_recipe_every_time() {
        var brief = house(5, 11, HALF_THE_STORE, 77L);

        assertThat(Structures.design(brief)).isPresent().isEqualTo(Structures.design(brief));
    }

    @Test
    void a_brief_and_a_recipe_asked_for_again_are_not_drawn_again() {
        var brief = house(5, 11, HALF_THE_STORE, 987_654_321L);
        long before = Structures.generated();
        var recipe = Structures.design(brief).orElseThrow();
        var emitted = Structures.emit(recipe);
        long drawn = Structures.generated();

        assertThat(drawn).isGreaterThan(before);
        assertThat(Structures.design(brief)).contains(recipe);
        assertThat(Structures.emit(recipe)).isEqualTo(emitted);
        assertThat(Structures.emit(recipe.id())).isEqualTo(emitted);
        assertThat(Structures.generated()).isEqualTo(drawn);
        // Asked for outright, a structure is drawn now: tests and debug look at the plan itself.
        Structures.generate(recipe);
        assertThat(Structures.generated()).isEqualTo(drawn + 1);
    }

    @Test
    void only_the_last_answers_are_remembered() {
        var remembered = new Remembered<Integer, String>(3);
        var made = new java.util.ArrayList<Integer>();
        java.util.function.Function<Integer, String> make = key -> {
            made.add(key);
            return "made " + key;
        };

        for (int key : new int[] {1, 2, 3, 1, 4, 1, 2}) {
            assertThat(remembered.get(key, make)).isEqualTo("made " + key);
        }

        // 1 was asked for again before 4 came, so 2 was the one forgotten, and made anew.
        assertThat(made).containsExactly(1, 2, 3, 4, 2);
        assertThat(remembered.size()).isEqualTo(3);
    }

    @Test
    void the_recipe_keeps_to_the_sizes_the_brief_allows() {
        for (long seed = 0; seed < 200; seed++) {
            var recipe = Structures.design(new Brief(HouseGenerator.TYPE, 1, 6, 8, 9, 12, "spruce", HALF_THE_STORE, seed))
                    .orElseThrow();

            assertThat(recipe.width()).isBetween(6, 8);
            assertThat(recipe.depth()).isBetween(9, 12);
            assertThat(recipe.palette()).isEqualTo("spruce");
            assertThat(recipe.version()).isEqualTo(HouseGenerator.VERSION);
        }
    }

    @Test
    void sizes_no_generator_builds_are_cut_to_those_it_does() {
        var recipe = Structures.design(house(1, 40, HALF_THE_STORE, 3L)).orElseThrow();

        assertThat(recipe.width()).isBetween(HouseGenerator.MIN_SIZE, HouseGenerator.MAX_SIZE);
        assertThat(Structures.design(house(2, 4, HALF_THE_STORE, 3L))).isEmpty();
        assertThat(Structures.design(house(20, 30, HALF_THE_STORE, 3L))).isEmpty();
    }

    /** The statistic the generator is held to: at least 95 briefs in 100 are answered in three tries. */
    @Test
    void nearly_every_brief_is_answered_within_its_tries() {
        long answered = LongStream.range(0, 1_000)
                .filter(seed -> Structures.design(house(5, 15, HALF_THE_STORE, seed)).isPresent()).count();

        assertThat(answered).isGreaterThanOrEqualTo(950);
    }

    @Test
    void no_recipe_takes_more_of_a_material_than_the_brief_allows() {
        long bound = 120;
        int answered = 0;
        for (long seed = 0; seed < 300; seed++) {
            var recipe = Structures.design(house(5, 15, bound, seed));
            if (recipe.isPresent()) {
                answered++;
                assertThat(Structures.emit(recipe.get()).orElseThrow().blueprint().bill().values())
                        .allMatch(amount -> amount <= bound);
            }
        }

        assertThat(answered).isBetween(1, 299);
        assertThat(Structures.design(house(5, 15, 10, 1L))).isEmpty();
    }

    /** No building may ask for more than half the base storage of a material: the largest house does not. */
    @Test
    void the_largest_house_fits_within_half_the_base_storage() {
        for (long seed = 0; seed < 50; seed++) {
            var bill = Structures.emit(Houses.recipe(HouseGenerator.MAX_SIZE, HouseGenerator.MAX_SIZE, seed)).orElseThrow()
                    .blueprint().bill();

            assertThat(bill.values()).allMatch(amount -> amount <= HALF_THE_STORE);
        }
    }

    @Test
    void what_no_generator_makes_is_not_designed() {
        assertThat(Structures.design(new Brief(HouseGenerator.TYPE, 7, 5, 11, 5, 11, "oak", HALF_THE_STORE, 1L))).isEmpty();
        assertThat(Structures.design(new Brief(HouseGenerator.TYPE, 3, 4, 9, 11, 9, 11, "oak", Long.MAX_VALUE, 1L))).isEmpty();
        assertThat(Structures.design(new Brief("tower", 1, 5, 11, 5, 11, "oak", HALF_THE_STORE, 1L))).isEmpty();
        assertThat(Structures.design(new Brief(HouseGenerator.TYPE, 1, 5, 11, 5, 11, "marble", HALF_THE_STORE, 1L))).isEmpty();
    }

    @Test
    void the_palette_follows_the_wood_the_village_holds_most_of() {
        var stock = Map.of(ResourceId.parse("oak_planks"), 30L, ResourceId.parse("spruce_log"), 8L,
                ResourceId.parse("birch_log"), 7L, ResourceId.parse("cobblestone"), 500L);

        assertThat(Palettes.forStock(good -> stock.getOrDefault(good, 0L))).isEqualTo("spruce");
        assertThat(Palettes.forStock(good -> 0L)).isEqualTo(Palettes.DEFAULT);
        assertThat(Palettes.WOODS).allMatch(wood -> Palettes.find(wood).isPresent());
        assertThat(Palettes.find("marble")).isEmpty();
    }
}
