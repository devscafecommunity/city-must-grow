package com.devscafe.citymustgrow.common.quest;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.bandit.HutSites;
import org.junit.jupiter.api.Test;

/**
 * The "Covil" bounty's lead (decision missoes §6, bandidos-e-desvantagem §4): a hideout's site
 * between {@link QuestLeads#HIDEOUT_NOT_WITHIN} and {@link QuestLeads#HIDEOUT_WITHIN} blocks of the
 * village, standing or still unvisited. {@link HutSites#FROM_ORIGIN} must leave that whole band
 * open for a village born anywhere, however close to the world's origin — a founding capital
 * commonly stands within a few hundred blocks of it.
 */
class QuestLeadsTest {

    /**
     * A village at the world's very origin (the worst case: every site in its lead band is at most
     * {@link HutSites#FROM_ORIGIN} from the origin too, since the village IS the origin here) must
     * still be able to draw a "Covil" lead, for some seed. Before the fix, {@code FROM_ORIGIN} (512)
     * being farther than {@code HIDEOUT_WITHIN} (400) excluded every site in the band, for every
     * seed, so the mission's own site generator could never give the village a hideout to point at.
     */
    @Test
    void a_village_at_the_worlds_origin_can_still_be_given_a_hideout_to_hunt() {
        assertThat(HutSites.FROM_ORIGIN).as("the origin's clearing must not swallow the whole lead band")
                .isLessThanOrEqualTo(QuestLeads.HIDEOUT_WITHIN);
        boolean anySeedGivesALead = false;
        for (long seed = 0; seed < 200 && !anySeedGivesALead; seed++) {
            anySeedGivesALead = HutSites.near(seed, 0, 0, QuestLeads.HIDEOUT_WITHIN).stream()
                    .anyMatch(site -> site.distanceTo(0, 0) >= QuestLeads.HIDEOUT_NOT_WITHIN);
        }
        assertThat(anySeedGivesALead).as("at least one of 200 seeds should give a village at the origin a hideout lead")
                .isTrue();
    }

    /**
     * The same for a village a little off the origin, as a generated capital usually is (R0: never
     * exactly at 0,0): the band must open up well before the lead's own farthest reach.
     */
    @Test
    void a_village_near_but_not_at_the_origin_can_still_be_given_a_hideout_to_hunt() {
        for (int offset : new int[] {0, 48, 96, 111}) {
            boolean anySeedGivesALead = false;
            for (long seed = 0; seed < 200 && !anySeedGivesALead; seed++) {
                anySeedGivesALead = HutSites.near(seed, offset, 0, QuestLeads.HIDEOUT_WITHIN).stream()
                        .anyMatch(site -> site.distanceTo(offset, 0) >= QuestLeads.HIDEOUT_NOT_WITHIN);
            }
            assertThat(anySeedGivesALead).as("a village " + offset + " blocks off the origin should still get a lead in 200 seeds")
                    .isTrue();
        }
    }
}
