package com.devscafe.citymustgrow.client.map;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** Every word the kingdom's map shows is in both languages. */
class MapWordsTest {

    private static JsonObject lang(String name) throws IOException {
        return GsonHelper.parse(Files.readString(Path.of("src/main/resources/assets/citymustgrow/lang/" + name + ".json")));
    }

    @Test
    void every_word_of_the_map_is_in_english_and_portuguese() throws IOException {
        var keys = new ArrayList<String>();
        for (var layer : MapLayer.values()) {
            keys.add("citymustgrow.map.layer." + layer.key());
            keys.add("citymustgrow.map.layer." + layer.key() + ".tip");
        }
        for (var section : KingdomMapScreen.Section.values()) {
            keys.add(section.key());
        }
        MapLegend.entries().stream().map(MapLegend.Entry::key).filter(key -> !key.contains("_of_test")).forEach(keys::add);
        for (int size = 0; size < MapSettings.SIZES.length; size++) {
            keys.add("citymustgrow.map.size." + size);
        }
        keys.addAll(List.of("citymustgrow.map.zoom_in", "citymustgrow.map.zoom_out", "citymustgrow.map.fit", "citymustgrow.map.here",
                "citymustgrow.map.stop", "citymustgrow.map.cursor", "citymustgrow.map.no_march", "citymustgrow.map.card.close",
                "citymustgrow.map.card.centre", "citymustgrow.map.card.march", "citymustgrow.map.card.track",
                "citymustgrow.map.card.untrack", "citymustgrow.map.card.track.tip", "citymustgrow.map.offers", "citymustgrow.map.caravan",
                "citymustgrow.map.caravan.along", "citymustgrow.map.mark.tip", "citymustgrow.map.quest.offered",
                "citymustgrow.map.quest.of", "citymustgrow.map.quest.days_given", "citymustgrow.map.quest.days_left",
                "citymustgrow.map.quest.talk", "citymustgrow.map.quest.settle", "citymustgrow.map.quest.unseen",
                "citymustgrow.map.quests.none", "citymustgrow.map.tracked", "citymustgrow.quest.show_on_map",
                "citymustgrow.quest.show_on_map.tip", "citymustgrow.quest.show_on_map.no_map", "citymustgrow.map.layer.minimap",
                "citymustgrow.map.layer.rotate", "citymustgrow.map.layer.coordinates"));
        var english = lang("en_us");
        var portuguese = lang("pt_pt");

        assertThat(keys).allMatch(english::has).allMatch(portuguese::has);
        for (var key : keys) {
            assertThat(count(portuguese.get(key).getAsString())).as(key).isEqualTo(count(english.get(key).getAsString()));
        }
    }

    private static long count(String text) {
        return text.chars().filter(c -> c == '%').count();
    }
}
