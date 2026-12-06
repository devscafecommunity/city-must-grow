package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class ContractCatalogTest {

    private static final ResourceId TOOLSMITH = ResourceId.parse("toolsmith");
    private static final ResourceId WEAPONSMITH = ResourceId.parse("weaponsmith");
    private static final ContractCatalog CATALOG = ContractCatalog.VANILLA;

    private static ToIntFunction<ResourceId> village(Map<ResourceId, Integer> best) {
        return profession -> best.getOrDefault(profession, 0);
    }

    @Test
    void a_plain_good_is_open_at_level_one_and_teaches_nothing() {
        var gate = CATALOG.gate(ResourceId.parse("gold_ingot"), 500, village(Map.of()));

        assertThat(gate.open()).isTrue();
        assertThat(gate.working()).isEqualTo(1);
        assertThat(gate.cap()).isEqualTo(1);
        assertThat(gate.entry()).isEmpty();
    }

    @Test
    void stone_tools_need_a_toolsmith() {
        var good = ResourceId.parse("stone_pickaxe");

        var without = CATALOG.gate(good, 0, village(Map.of()));
        assertThat(without.refusal()).contains(ContractCatalog.Refusal.NO_CRAFTSMAN);

        var with = CATALOG.gate(good, 0, village(Map.of(TOOLSMITH, 1)));
        assertThat(with.open()).isTrue();
        assertThat(with.cap()).isEqualTo(1);
    }

    @Test
    void a_diamond_pickaxe_needs_a_master_toolsmith_and_a_contract_at_the_top() {
        var good = ResourceId.parse("diamond_pickaxe");

        assertThat(CATALOG.gate(good, 500, village(Map.of(TOOLSMITH, 4))).refusal())
                .contains(ContractCatalog.Refusal.NO_CRAFTSMAN);
        var young = CATALOG.gate(good, 0, village(Map.of(TOOLSMITH, 5)));
        assertThat(young.refusal()).contains(ContractCatalog.Refusal.LEVEL_TOO_LOW);
        assertThat(young.cap()).isEqualTo(5);
        assertThat(young.tier()).isEqualTo(5);
        assertThat(CATALOG.gate(good, 250, village(Map.of(TOOLSMITH, 5))).open()).isTrue();
    }

    @Test
    void of_two_craftsmen_who_sell_a_good_the_contract_grows_under_the_better_one() {
        var good = ResourceId.parse("iron_axe");

        var gate = CATALOG.gate(good, 80, village(Map.of(TOOLSMITH, 5, WEAPONSMITH, 1)));

        assertThat(gate.open()).isTrue();
        assertThat(gate.cap()).isEqualTo(5);
        assertThat(gate.entry().map(ContractCatalog.Entry::profession)).isEqualTo(Optional.of(TOOLSMITH));
        assertThat(gate.working()).isEqualTo(3);
    }

    @Test
    void every_vanilla_good_has_its_level_and_a_vanilla_profession() {
        for (var good : new String[] {"bread", "iron_helmet", "diamond_sword", "name_tag", "bell"}) {
            var entries = CATALOG.entries(ResourceId.parse(good));
            assertThat(entries).as(good).isNotEmpty();
            entries.forEach(entry -> assertThat(entry.profession().namespace()).isEqualTo("minecraft"));
        }
        assertThat(CATALOG.entries(ResourceId.parse("bell"))).extracting(ContractCatalog.Entry::tier).containsOnly(2);
    }
}
