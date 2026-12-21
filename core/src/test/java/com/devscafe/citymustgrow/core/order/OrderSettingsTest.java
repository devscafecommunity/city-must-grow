package com.devscafe.citymustgrow.core.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderSettingsTest {

    @Test
    void the_shipped_numbers_hold() {
        var settings = OrderSettings.DEFAULT;

        assertThat(settings.enabled()).isTrue();
        assertThat(settings.withEnabled(false).enabled()).isFalse();
        assertThat(settings.withEnabled(false).withEnabled(true)).isEqualTo(settings);
        assertThat(settings.markup(0)).isEqualTo(5_000);
        assertThat(settings.markup(256)).isEqualTo(10_000);
        assertThat(settings.markup(512)).isEqualTo(15_000);
    }

    @Test
    void nonsense_is_refused() {
        assertThatThrownBy(() -> new OrderSettings(true, 3, 10, 0, 32, 512, 128, 5_000, 10_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderSettings(true, 3, 10, 2, 32, 0, 128, 5_000, 10_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderSettings(true, -1, 10, 2, 32, 512, 128, 5_000, 10_000))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void an_order_brings_something_and_takes_a_day() {
        var village = new VillageId(new UUID(1, 2));
        var goods = new TreeMap<>(Map.of(ResourceId.parse("coal"), 3L));

        assertThat(new MaterialOrder(village, goods, 1, 5, 6).size()).isEqualTo(3);
        assertThatThrownBy(() -> new MaterialOrder(village, goods, 1, 5, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaterialOrder(village, new TreeMap<>(), 1, 5, 6)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaterialOrder(village, new TreeMap<>(Map.of(ResourceId.parse("coal"), 0L)), 1, 5, 6))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
