package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Life;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

class VillageCodecsTest {

    @Test
    void invalid_resource_ids_are_reported_as_errors_not_exceptions() {
        var result = VillageCodecs.RESOURCE_ID.parse(JsonOps.INSTANCE, new JsonPrimitive("Not Valid:x"));

        assertThat(result.error()).isPresent();
    }

    @Test
    void what_threatened_a_village_lately_is_saved_with_its_life() {
        var life = new Life.State(1, 0, java.util.List.of(), new java.util.TreeMap<>(), java.util.List.of(
                new Incidents.Count(4, Incidents.Kind.HOSTILES_SEEN, 7),
                new Incidents.Count(5, Incidents.Kind.VILLAGERS_KILLED, 1)));

        var saved = VillageCodecs.LIFE.encodeStart(JsonOps.INSTANCE, life).getOrThrow();

        assertThat(VillageCodecs.LIFE.parse(JsonOps.INSTANCE, saved).getOrThrow()).isEqualTo(life);
        assertThat(saved.toString()).contains("\"kind\":\"hostiles_seen\"");
    }

    @Test
    void how_a_village_has_fared_is_saved_with_its_life() {
        var life = new Life.State(0, 0, java.util.List.of(), new java.util.TreeMap<>(), java.util.List.of(),
                new com.devscafe.citymustgrow.core.village.Fortune.State(5, 3, 41, 9, 12));

        var saved = VillageCodecs.LIFE.encodeStart(JsonOps.INSTANCE, life).getOrThrow();

        assertThat(VillageCodecs.LIFE.parse(JsonOps.INSTANCE, saved).getOrThrow()).isEqualTo(life);
        assertThat(saved.toString()).contains("\"peak\":5").contains("\"short_days\":3").contains("\"hard_days\":9")
                .contains("\"founded\":12");
    }

    @Test
    void a_life_saved_before_villages_declined_never_fell() {
        var old = net.minecraft.util.GsonHelper.parse("{\"hunger_days\": 2}");

        var life = VillageCodecs.LIFE.parse(JsonOps.INSTANCE, old).getOrThrow();

        assertThat(life.fortune()).isEqualTo(com.devscafe.citymustgrow.core.village.Fortune.State.NEW);
    }

    @Test
    void a_life_saved_before_the_counts_has_seen_nothing() {
        var old = net.minecraft.util.GsonHelper.parse("{\"hunger_days\": 2}");

        var life = VillageCodecs.LIFE.parse(JsonOps.INSTANCE, old).getOrThrow();

        assertThat(life.hungerDays()).isEqualTo(2);
        assertThat(life.incidents()).isEmpty();
    }

    @Test
    void an_improvement_is_saved_with_the_building_it_replaces() {
        var house = com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:house");
        var old = new com.devscafe.citymustgrow.core.village.Lot(house,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 7, 7);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(
                com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:improved_house"),
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 8), 7, 13);
        var work = com.devscafe.citymustgrow.core.village.Construction.upgrade(lot,
                com.devscafe.citymustgrow.api.ResourceId.parse("minecraft:village/plains/houses/plains_medium_house_2"), 2,
                new com.devscafe.citymustgrow.core.village.Construction.Replaced(old,
                        com.devscafe.citymustgrow.api.ResourceId.parse("minecraft:village/plains/houses/plains_small_house_1"), 3));
        work.advance();

        var saved = VillageCodecs.CONSTRUCTION.encodeStart(JsonOps.INSTANCE, work.state()).getOrThrow();
        var read = VillageCodecs.CONSTRUCTION.parse(JsonOps.INSTANCE, saved).getOrThrow();

        assertThat(read).isEqualTo(work.state());
        assertThat(com.devscafe.citymustgrow.core.village.Construction.restore(read).replaces()).isEqualTo(work.replaces());
    }

    @Test
    void a_joined_work_and_a_demolition_are_saved_as_what_they_are() {
        var house = com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:house");
        var small = com.devscafe.citymustgrow.api.ResourceId.parse("minecraft:village/plains/houses/plains_small_house_1");
        var old = new com.devscafe.citymustgrow.core.village.Lot(house,
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 5, 5);
        var neighbour = new com.devscafe.citymustgrow.core.village.Lot(house,
                new com.devscafe.citymustgrow.core.village.Position(17, 64, 10), 5, 5);
        var lot = new com.devscafe.citymustgrow.core.village.Lot(
                com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:improved_house"),
                new com.devscafe.citymustgrow.core.village.Position(10, 63, 10), 11, 5);
        var joining = com.devscafe.citymustgrow.core.village.Construction.joining(lot,
                com.devscafe.citymustgrow.api.ResourceId.parse("minecraft:village/plains/houses/plains_medium_house_2"), 2,
                new com.devscafe.citymustgrow.core.village.Construction.Replaced(old, small, 3),
                java.util.List.of(new com.devscafe.citymustgrow.core.village.Construction.Replaced(neighbour, small, 1)));
        var demolition = com.devscafe.citymustgrow.core.village.Construction.demolition(neighbour, small, 1);
        demolition.advance();

        for (var work : java.util.List.of(joining, demolition)) {
            var saved = VillageCodecs.CONSTRUCTION.encodeStart(JsonOps.INSTANCE, work.state()).getOrThrow();
            var read = VillageCodecs.CONSTRUCTION.parse(JsonOps.INSTANCE, saved).getOrThrow();

            assertThat(read).isEqualTo(work.state());
            var restored = com.devscafe.citymustgrow.core.village.Construction.restore(read);
            assertThat(restored.absorbs()).isEqualTo(work.absorbs());
            assertThat(restored.demolition()).isEqualTo(work.demolition());
        }
        assertThat(joining.takesDown()).hasSize(2);
        assertThat(demolition.takesDown()).isEmpty();
    }

    @Test
    void a_work_saved_before_improvements_replaces_nothing() {
        var saved = net.minecraft.util.GsonHelper.parse("""
                {"lot": {"building": "citymustgrow:house", "origin": [1, 63, 2], "width": 7, "depth": 7},
                 "blueprint": "minecraft:village/plains/houses/plains_small_house_1", "rotation": 1, "steps_done": 4}
                """);

        var read = VillageCodecs.CONSTRUCTION.parse(JsonOps.INSTANCE, saved);

        assertThat(read.result()).hasValueSatisfying(state -> {
            assertThat(state.replaces()).isEmpty();
            assertThat(state.repair()).isFalse();
        });
    }
}
