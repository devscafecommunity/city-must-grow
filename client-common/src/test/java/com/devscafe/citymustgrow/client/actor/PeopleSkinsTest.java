package com.devscafe.citymustgrow.client.actor;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ActorView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Every outfit has its people drawn, and everyone wears one of them, the same always. */
class PeopleSkinsTest {

    private static final Path ASSETS = Path.of("src", "main", "resources", "assets", "citymustgrow");

    @Test
    void every_outfit_and_look_has_a_skin_of_the_players_size() throws Exception {
        for (var outfit : ActorView.OUTFITS) {
            for (int look = 0; look < ActorView.LOOKS; look++) {
                var id = PeopleSkins.generated(outfit, look);
                var file = ASSETS.resolve(id.getPath());
                assertThat(file).exists();
                var image = javax.imageio.ImageIO.read(Files.newInputStream(file));
                assertThat(image.getWidth()).isEqualTo(64);
                assertThat(image.getHeight()).isEqualTo(64);
            }
        }
        assertThat(PeopleSkins.generated("no_such_office", 3).getPath()).isEqualTo("textures/entity/people/townsfolk_3.png");
    }

    @Test
    void someone_always_has_the_same_look_and_the_looks_are_all_worn() {
        var looks = new TreeSet<Integer>();
        for (int i = 0; i < 400; i++) {
            var who = new UUID(i * 7_919L, i * 104_729L);
            assertThat(ActorView.look(who)).isEqualTo(ActorView.look(new UUID(i * 7_919L, i * 104_729L)));
            looks.add(ActorView.look(who));
        }
        assertThat(looks).hasSize(ActorView.LOOKS);
        assertThat(ActorView.outfitOf("guard")).isEqualTo("guard");
        assertThat(ActorView.outfitOf("envoy")).isEqualTo(ActorView.DEFAULT_OUTFIT);
    }

    @Test
    void a_troop_wears_its_own_skins_four_people_of_them() throws Exception {
        assertThat(ActorView.outfitOf("troop/desert/spearman")).isEqualTo("troop/desert/spearman");
        assertThat(ActorView.outfitOf("troop/Desert/../x")).isEqualTo(ActorView.DEFAULT_OUTFIT);
        var looks = new TreeSet<Integer>();
        for (int i = 0; i < 200; i++) {
            looks.add(ActorView.look(new UUID(i * 31L, i * 7_919L), "troop/desert/spearman"));
        }
        assertThat(looks).containsExactly(0, 1, 2, 3);
        for (int look = 0; look < ActorView.TROOP_LOOKS; look++) {
            var id = PeopleSkins.generated("troop/desert/spearman", look);
            assertThat(id.getPath()).isEqualTo("textures/entity/people/troop/desert/spearman_" + look + ".png");
            var image = javax.imageio.ImageIO.read(Files.newInputStream(ASSETS.resolve(id.getPath())));
            assertThat(image.getWidth()).isEqualTo(64);
        }
    }
}
