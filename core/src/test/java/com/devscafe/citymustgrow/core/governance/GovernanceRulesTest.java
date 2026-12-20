package com.devscafe.citymustgrow.core.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The governance port, the realms, the charter's site, taxes, wages and the stages of unrest. */
class GovernanceRulesTest {

    private static final UUID KING = new UUID(1, 1);
    private static final UUID OTHER = new UUID(2, 2);
    private static final VillageId ROYAL = new VillageId(new UUID(3, 3));
    private static final VillageId FREE = new VillageId(new UUID(4, 4));

    @Test
    void the_king_governs_his_village_and_nobody_governs_a_free_one() {
        var realms = new Realms();
        realms.put(Reign.crowned(ROYAL, KING, "Rei", 12, GovernanceSettings.DEFAULT));
        Governors port = realms;
        assertThat(port.governs(KING, ROYAL)).isTrue();
        assertThat(port.governs(OTHER, ROYAL)).isFalse();
        assertThat(port.governs(KING, FREE)).isFalse();
        assertThat(port.ruler(ROYAL)).isEqualTo(Ruler.king(KING, "Rei", 12));
        assertThat(port.ruler(ROYAL).kind()).isEqualTo(Ruler.Kind.KING);
        assertThat(port.ruler(FREE)).isEqualTo(Ruler.NONE);
        assertThat(realms.of(KING)).hasSize(1);
        assertThat(realms.of(OTHER)).isEmpty();
        realms.end(ROYAL);
        assertThat(port.governs(KING, ROYAL)).isFalse();
        assertThat(Governors.NOBODY.governs(KING, ROYAL)).isFalse();
        assertThat(new Realms(List.of(Reign.crowned(ROYAL, KING, "Rei", 0, GovernanceSettings.DEFAULT))).all()).hasSize(1);
    }

    @Test
    void the_default_port_check_is_the_rulers_player() {
        Governors port = village -> village.equals(ROYAL) ? Ruler.king(KING, "Rei", 0) : Ruler.NONE;
        assertThat(port.governs(KING, ROYAL)).isTrue();
        assertThat(port.governs(OTHER, ROYAL)).isFalse();
        assertThat(port.governs(KING, FREE)).isFalse();
    }

    @Test
    void a_ruler_is_a_player_and_nobody_is_none() {
        assertThatThrownBy(() -> new Ruler(Ruler.Kind.KING, Optional.empty(), "", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ruler(Ruler.Kind.NONE, Optional.of(KING), "", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Ruler.NONE.is(KING)).isFalse();
    }

    @Test
    void a_realm_is_founded_far_from_every_village_by_a_player_not_yet_king() {
        var settings = GovernanceSettings.DEFAULT;
        var spot = new Position(1000, 64, 1000);
        var far = new Position(1000 + settings.foundingDistance(), 70, 1000);
        var near = new Position(1000 + settings.foundingDistance() - 1, 70, 1000);
        assertThat(Charter.verdict(settings, spot, List.of(far), 0)).isEqualTo(Charter.Verdict.GO);
        assertThat(Charter.verdict(settings, spot, List.of(far, near), 0)).isEqualTo(Charter.Verdict.TOO_NEAR);
        assertThat(Charter.verdict(settings, spot, List.of(), 1)).isEqualTo(Charter.Verdict.ALREADY_KING);
        var off = new GovernanceSettings(false, 5, 160, 1, 60, 3, 350, 2, 20, 3, 3, 200);
        assertThat(Charter.verdict(off, spot, List.of(), 0)).isEqualTo(Charter.Verdict.DISABLED);
    }

    @Test
    void the_shipped_founding_distance_keeps_a_realm_off_its_neighbours_land() {
        // A village's land reaches 128 blocks at most (Land.MAX_REACH): a realm is not founded in it.
        assertThat(GovernanceSettings.DEFAULT.foundingDistance()).isGreaterThanOrEqualTo(128);
        assertThat(GovernanceSettings.DEFAULT.realmsPerPlayer()).isEqualTo(1);
        assertThat(GovernanceSettings.DEFAULT.graceDays()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void taxes_and_wages_carry_their_fractions_over_whole_days() {
        long low = 0;
        long medium = 0;
        long high = 0;
        long none = 0;
        for (long day = 0; day < 10; day++) {
            none += Tax.NONE.due(10, day);
            low += Tax.LOW.due(10, day);
            medium += Tax.MEDIUM.due(10, day);
            high += Tax.HIGH.due(10, day);
        }
        assertThat(none).isZero();
        assertThat(low).isEqualTo(5);
        assertThat(medium).isEqualTo(10);
        assertThat(high).isEqualTo(20);
        long wages = 0;
        for (long day = 0; day < 10; day++) {
            wages += GovernanceSettings.DEFAULT.wages(3, day);
        }
        assertThat(wages).isEqualTo(6);
        assertThat(Tax.HIGH.mood()).isLessThan(Tax.MEDIUM.mood());
        assertThat(Tax.MEDIUM.mood()).isLessThan(Tax.LOW.mood());
        assertThat(Tax.NONE.mood()).isPositive();
    }

    @Test
    void the_stages_of_unrest_begin_at_their_floors() {
        assertThat(Unrest.of(100)).isEqualTo(Unrest.CONTENT);
        assertThat(Unrest.of(60)).isEqualTo(Unrest.CONTENT);
        assertThat(Unrest.of(59)).isEqualTo(Unrest.CALM);
        assertThat(Unrest.of(40)).isEqualTo(Unrest.CALM);
        assertThat(Unrest.of(39)).isEqualTo(Unrest.COMPLAINING);
        assertThat(Unrest.of(25)).isEqualTo(Unrest.COMPLAINING);
        assertThat(Unrest.of(24)).isEqualTo(Unrest.RIOTING);
        assertThat(Unrest.of(10)).isEqualTo(Unrest.RIOTING);
        assertThat(Unrest.of(9)).isEqualTo(Unrest.REVOLT);
        assertThat(Unrest.of(0)).isEqualTo(Unrest.REVOLT);
        assertThat(Unrest.REVOLT.worseThan(Unrest.RIOTING)).isTrue();
        assertThat(Unrest.CALM.worseThan(Unrest.COMPLAINING)).isFalse();
    }

    @Test
    void settings_out_of_range_are_refused() {
        assertThatThrownBy(() -> new GovernanceSettings(true, -1, 160, 1, 60, 3, 350, 2, 20, 3, 3, 200))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GovernanceSettings(true, 5, 160, 1, 101, 3, 350, 2, 20, 3, 3, 200))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GovernanceSettings(true, 5, 160, 1, 60, 3, 1001, 2, 20, 3, 3, 200))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GovernanceSettings(true, 5, 160, 1, 60, 0, 350, 2, 20, 3, 3, 200))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_reign_starts_untaxed_without_a_decree_and_young() {
        var reign = Reign.crowned(ROYAL, KING, "Rei", 100, GovernanceSettings.DEFAULT);
        assertThat(reign.tax()).isEqualTo(Tax.NONE);
        assertThat(reign.decree()).isEmpty();
        assertThat(reign.contentment()).isEqualTo(GovernanceSettings.DEFAULT.startContentment());
        assertThat(reign.young(100, GovernanceSettings.DEFAULT)).isTrue();
        assertThat(reign.young(100 + GovernanceSettings.DEFAULT.graceDays(), GovernanceSettings.DEFAULT)).isFalse();
        assertThat(reign.ruler().since()).isEqualTo(100);
        assertThat(reign.garrison()).isEqualTo(Reign.FREE);
        assertThat(reign.withGarrison(2).garrison()).isEqualTo(2);
        assertThat(reign.withGarrison(-1).garrison()).isZero();
        assertThat(reign.withGarrison(2).withTax(Tax.LOW).withDecree(Decree.FEAST, 101).collected().garrison()).isEqualTo(2);
    }
}
