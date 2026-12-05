package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class DeclaredFormatTest {

    @Test
    void a_file_without_a_format_is_the_current_one() {
        assertThat(ContentLoader.declaredFormat(new JsonObject())).isEqualTo(ContentLoader.FORMAT);
    }

    @Test
    void a_declared_format_is_read() {
        var json = new JsonObject();
        json.addProperty("format", 7);

        assertThat(ContentLoader.declaredFormat(json)).isEqualTo(7);
    }

    @Test
    void a_format_that_is_not_a_number_is_ignored() {
        var json = new JsonObject();
        json.addProperty("format", "new");

        assertThat(ContentLoader.declaredFormat(json)).isEqualTo(ContentLoader.FORMAT);
    }
}
