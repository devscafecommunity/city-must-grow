package com.devscafe.citymustgrow.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.mojang.serialization.JsonOps;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

class VillageCodecsTest {

    @Test
    void invalid_resource_ids_are_reported_as_errors_not_exceptions() {
        var result = VillageCodecs.RESOURCE_ID.parse(JsonOps.INSTANCE, new JsonPrimitive("Not Valid:x"));

        assertThat(result.error()).isPresent();
    }
}
