package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContractLeaseTest {

    @Test
    void a_new_contract_has_a_week_paid() {
        var terms = ContractTerms.fresh(3);

        assertThat(ContractLease.due(terms, 9)).isFalse();
        assertThat(ContractLease.due(terms, 10)).isTrue();
        assertThat(ContractLease.daysLeft(terms, 5)).isEqualTo(5);
    }

    @Test
    void the_rent_grows_with_the_level() {
        assertThat(ContractLease.rent(1)).isEqualTo(4);
        assertThat(ContractLease.rent(3)).isEqualTo(8);
        assertThat(ContractLease.rent(5)).isEqualTo(12);
    }

    @Test
    void a_late_renewal_starts_on_the_day_it_is_paid() {
        var lapsed = ContractTerms.fresh(0);

        var renewed = ContractLease.renewed(lapsed, 30);

        assertThat(renewed.paidUntilDay()).isEqualTo(30 + ContractLease.DAYS);
        assertThat(ContractLease.daysLeft(renewed, 40)).isZero();
    }
}
