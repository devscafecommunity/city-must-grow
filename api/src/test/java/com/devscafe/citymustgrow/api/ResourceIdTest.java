package com.devscafe.citymustgrow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ResourceIdTest {

    @Test
    void parses_namespaced_ids() {
        var id = ResourceId.parse("minecraft:oak_log");

        assertThat(id.namespace()).isEqualTo("minecraft");
        assertThat(id.path()).isEqualTo("oak_log");
        assertThat(id).hasToString("minecraft:oak_log");
    }

    @Test
    void ids_without_namespace_default_to_minecraft() {
        assertThat(ResourceId.parse("bread")).isEqualTo(ResourceId.of("minecraft", "bread"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Upper:case", "a:b:c", "ns:", ":path", "with space:x"})
    void rejects_invalid_ids(String raw) {
        assertThatThrownBy(() -> ResourceId.parse(raw)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void orders_by_namespace_then_path() {
        assertThat(ResourceId.parse("a:z")).isLessThan(ResourceId.parse("b:a"));
        assertThat(ResourceId.parse("a:a")).isLessThan(ResourceId.parse("a:b"));
    }
}
