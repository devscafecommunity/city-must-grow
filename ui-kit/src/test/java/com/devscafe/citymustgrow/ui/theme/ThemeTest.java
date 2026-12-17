package com.devscafe.citymustgrow.ui.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ThemeTest {

    private static int number(String json, String key) {
        var found = java.util.regex.Pattern.compile("\"" + key + "\":\\s*(\\d+)").matcher(json);
        assertThat(found.find()).as(key).isTrue();
        return Integer.parseInt(found.group(1));
    }

    private static InputStream resource(String path) {
        return ThemeTest.class.getResourceAsStream("/assets/citymustgrow/textures/gui/sprites/" + path);
    }

    @Test
    void every_frame_of_the_parchment_theme_has_its_sprite_and_every_tone_its_opaque_colour() throws IOException {
        var theme = Themes.PARCHMENT;
        for (var frame : Frame.values()) {
            var sprite = theme.sprite(frame);
            assertThat(sprite.getNamespace()).isEqualTo("citymustgrow");
            try (var in = resource(sprite.getPath() + ".png")) {
                assertThat(in).as(frame + " has its sprite").isNotNull();
                assertThat(ImageIO.read(in)).as(frame + " is a png").isNotNull();
            }
        }
        for (var tone : Tone.values()) {
            assertThat(theme.color(tone) >>> 24).as(tone + " is opaque").isEqualTo(0xFF);
        }
    }

    @Test
    void a_nine_slice_sprite_is_as_big_as_it_says_and_its_border_leaves_a_middle_to_tile() throws IOException {
        for (var frame : Frame.values()) {
            var path = Themes.PARCHMENT.sprite(frame).getPath();
            try (var meta = resource(path + ".png.mcmeta"); var png = resource(path + ".png")) {
                if (meta == null) {
                    continue;
                }
                var image = ImageIO.read(png);
                var json = new String(meta.readAllBytes(), StandardCharsets.UTF_8);
                assertThat(json).contains("\"type\": \"nine_slice\"");
                assertThat(number(json, "width")).as(frame + " width").isEqualTo(image.getWidth());
                assertThat(number(json, "height")).as(frame + " height").isEqualTo(image.getHeight());
                int border = number(json, "border");
                assertThat(border * 2).as(frame + " border").isLessThan(Math.min(image.getWidth(), image.getHeight()));
                // What is laid inside a frame keeps clear of its border.
                var inside = Themes.PARCHMENT.inside(frame);
                if (!inside.equals(com.devscafe.citymustgrow.ui.layout.Insets.NONE) && frame != Frame.GAUGE) {
                    assertThat(Math.min(inside.left(), inside.top())).as(frame + " keeps its content off its border")
                            .isGreaterThanOrEqualTo(Math.min(border, 3));
                }
            }
        }
    }
}
