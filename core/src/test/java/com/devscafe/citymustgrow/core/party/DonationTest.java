package com.devscafe.citymustgrow.core.party;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Donating a follower to a village's garrison (decision guarnicao-doacao-de-tropas): only one with a body may go. */
class DonationTest {

    @Test
    void aFollowerWithABodyIsEligible() {
        assertThat(Donation.eligible(Stance.FOLLOW)).isTrue();
        assertThat(Donation.eligible(Stance.WAIT)).isTrue();
    }

    @Test
    void aStashedFollowerHasNoBodyToHandOver() {
        assertThat(Donation.eligible(Stance.STASHED)).isFalse();
    }
}
