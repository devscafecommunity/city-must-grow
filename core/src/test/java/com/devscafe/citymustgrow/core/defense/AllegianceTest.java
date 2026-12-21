package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Who is on whose side (playtest 2026-12-20: «mercenários quando atiram em si próprios ficam a
 * agredir uns aos outros e brigam entre si»): an archer's stray arrow into a comrade must neither
 * hurt them nor turn them on each other.
 */
class AllegianceTest {

    private static final UUID ANA = new UUID(0, 1);
    private static final UUID RUI = new UUID(0, 2);
    private static final VillageId VALE = new VillageId(new UUID(1, 1));
    private static final VillageId MONTE = new VillageId(new UUID(1, 2));

    @Test
    void two_followers_of_one_player_are_allies_and_spare_each_other() {
        var a = Allegiance.follower(ANA);
        var b = Allegiance.follower(ANA);

        assertThat(a.allies(b)).isTrue();
        assertThat(b.allies(a)).isTrue();
        assertThat(a.spares(b)).isTrue();
    }

    @Test
    void two_guards_of_one_village_are_allies_and_spare_each_other() {
        assertThat(Allegiance.garrison(VALE).allies(Allegiance.garrison(VALE))).isTrue();
        assertThat(Allegiance.garrison(VALE).spares(Allegiance.garrison(VALE))).isTrue();
    }

    @Test
    void the_realm_is_one_side_villages_and_parties_alike() {
        // A stray arrow from a retinue into a village's guard must not start a brawl either.
        assertThat(Allegiance.follower(ANA).allies(Allegiance.garrison(VALE))).isTrue();
        assertThat(Allegiance.garrison(VALE).allies(Allegiance.garrison(MONTE))).isTrue();
        assertThat(Allegiance.follower(ANA).allies(Allegiance.follower(RUI))).isTrue();
        assertThat(Allegiance.garrison(MONTE).spares(Allegiance.follower(RUI))).isTrue();
    }

    @Test
    void the_people_are_spared_by_the_realm_s_arms() {
        assertThat(Allegiance.garrison(VALE).spares(Allegiance.PEOPLE)).isTrue();
        assertThat(Allegiance.follower(ANA).spares(Allegiance.PEOPLE)).isTrue();
    }

    @Test
    void a_follower_never_takes_the_player_who_leads_them_and_spares_them() {
        var follower = Allegiance.follower(ANA);

        assertThat(follower.allies(Allegiance.player(ANA))).isTrue();
        assertThat(Allegiance.player(ANA).allies(follower)).isTrue();
        assertThat(follower.spares(Allegiance.player(ANA))).isTrue();
    }

    @Test
    void another_player_is_no_ally_of_someone_else_s_followers() {
        assertThat(Allegiance.follower(ANA).allies(Allegiance.player(RUI))).isFalse();
        assertThat(Allegiance.follower(ANA).spares(Allegiance.player(RUI))).isFalse();
        assertThat(Allegiance.garrison(VALE).spares(Allegiance.player(ANA))).isFalse();
    }

    @Test
    void a_player_s_own_blows_are_never_spared() {
        // Players answer for what they hit (the village's grievances read it): only the realm's arms are held back.
        assertThat(Allegiance.player(ANA).spares(Allegiance.follower(ANA))).isFalse();
        assertThat(Allegiance.player(ANA).spares(Allegiance.garrison(VALE))).isFalse();
    }

    @Test
    void someone_of_no_side_is_nobody_s_ally() {
        assertThat(Allegiance.NONE.allies(Allegiance.NONE)).isFalse();
        assertThat(Allegiance.NONE.allies(Allegiance.garrison(VALE))).isFalse();
        assertThat(Allegiance.garrison(VALE).allies(Allegiance.NONE)).isFalse();
        assertThat(Allegiance.NONE.spares(Allegiance.follower(ANA))).isFalse();
        assertThat(Allegiance.player(ANA).allies(Allegiance.player(ANA))).isFalse();
        assertThat(Allegiance.PEOPLE.spares(Allegiance.PEOPLE)).isFalse();
    }
}
