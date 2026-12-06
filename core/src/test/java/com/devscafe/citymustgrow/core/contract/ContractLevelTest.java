package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import org.junit.jupiter.api.Test;

class ContractLevelTest {

    @Test
    void levels_follow_the_villager_thresholds() {
        assertThat(ContractLevel.of(0)).isEqualTo(1);
        assertThat(ContractLevel.of(9)).isEqualTo(1);
        assertThat(ContractLevel.of(10)).isEqualTo(2);
        assertThat(ContractLevel.of(69)).isEqualTo(2);
        assertThat(ContractLevel.of(70)).isEqualTo(3);
        assertThat(ContractLevel.of(150)).isEqualTo(4);
        assertThat(ContractLevel.of(250)).isEqualTo(5);
        assertThat(ContractLevel.of(10_000)).isEqualTo(5);
        assertThat(ContractLevel.threshold(3)).isEqualTo(70);
        assertThat(ContractLevel.next(3)).isEqualTo(150);
        assertThat(ContractLevel.next(5)).isEqualTo(250);
    }

    @Test
    void xp_never_passes_the_level_of_the_best_craftsman() {
        long xp = 0;
        for (int i = 0; i < 1_000; i++) {
            xp = ContractLevel.gain(xp, ContractLevel.XP_PER_TRADE, 2);
        }
        assertThat(ContractLevel.of(xp)).isEqualTo(2);
        assertThat(xp).isEqualTo(69);

        xp = ContractLevel.gain(xp, 1, 3);
        assertThat(ContractLevel.of(xp)).isEqualTo(3);
    }

    @Test
    void xp_already_earned_is_kept_when_the_craftsman_is_gone() {
        assertThat(ContractLevel.gain(200, 1, 1)).isEqualTo(200);
        assertThat(ContractLevel.working(200, 1)).isEqualTo(1);
        assertThat(ContractLevel.working(200, 5)).isEqualTo(4);
    }

    @Test
    void a_master_lets_a_contract_reach_the_top_and_stay_there() {
        long xp = 0;
        for (int i = 0; i < 400; i++) {
            xp = ContractLevel.gain(xp, 1, 5);
        }
        assertThat(xp).isEqualTo(250);
        assertThat(ContractLevel.of(xp)).isEqualTo(5);
    }

    @Test
    void the_daily_trades_grow_to_three_times_the_base() {
        assertThat(ContractLevel.dailyTrades(1, 24)).isEqualTo(24);
        assertThat(ContractLevel.dailyTrades(2, 24)).isEqualTo(36);
        assertThat(ContractLevel.dailyTrades(3, 24)).isEqualTo(48);
        assertThat(ContractLevel.dailyTrades(5, 24)).isEqualTo(72);
        assertThat(ContractLevel.dailyTrades(9, 24)).isEqualTo(72);
    }

    @Test
    void gaining_never_loses_xp_nor_skips_the_cap_whatever_the_order() {
        var random = new Random(23);
        for (int run = 0; run < 2_000; run++) {
            long xp = random.nextInt(300);
            int cap = 1 + random.nextInt(5);
            long amount = random.nextInt(50);
            long after = ContractLevel.gain(xp, amount, cap);
            assertThat(after).isGreaterThanOrEqualTo(xp);
            if (after > xp) {
                assertThat(ContractLevel.of(after)).isLessThanOrEqualTo(cap);
            }
        }
    }
}
