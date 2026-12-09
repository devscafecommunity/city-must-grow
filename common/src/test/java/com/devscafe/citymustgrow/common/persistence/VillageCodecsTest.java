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
    void a_life_saved_before_the_counts_has_seen_nothing() {
        var old = net.minecraft.util.GsonHelper.parse("{\"hunger_days\": 2}");

        var life = VillageCodecs.LIFE.parse(JsonOps.INSTANCE, old).getOrThrow();

        assertThat(life.hungerDays()).isEqualTo(2);
        assertThat(life.incidents()).isEmpty();
    }
}
