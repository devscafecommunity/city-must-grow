package com.devscafe.citymustgrow.core.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class ContractBookTest {

    private static final UUID ALEX = new UUID(1, 1);
    private static final UUID BEA = new UUID(2, 2);
    private static final Optional<VillageId> FEIRA = Optional.of(new VillageId(new UUID(9, 9)));
    private static final Predicate<ContractBook.Site> NOTHING_STANDS = site -> false;
    private static final Predicate<ContractBook.Site> EVERYTHING_STANDS = site -> true;

    private final ContractBook book = new ContractBook(new ContractBook.Limits(2, 3, 2));

    private static ContractBook.Site site(int x, UUID owner) {
        return new ContractBook.Site("overworld", new Position(x, 64, 0), owner, FEIRA);
    }

    private static UUID id(long n) {
        return new UUID(0, n);
    }

    @Test
    void a_new_contract_is_registered_and_confirmed_where_it_stands() {
        assertThat(book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
        assertThat(book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
        assertThat(book.sites()).hasSize(1);
    }

    @Test
    void a_copy_of_a_contract_that_still_stands_elsewhere_is_refused() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);

        assertThat(book.claim(id(1), site(100, ALEX), 0, EVERYTHING_STANDS)).isEqualTo(ContractBook.Claim.DUPLICATE);
        assertThat(book.find(id(1)).orElseThrow().pos().x()).isZero();
    }

    @Test
    void a_moved_contract_is_the_same_one() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);

        assertThat(book.claim(id(1), site(100, ALEX), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.MOVED);
        assertThat(book.find(id(1)).orElseThrow().pos().x()).isEqualTo(100);
    }

    @Test
    void an_owner_a_village_and_a_chunk_have_their_limits() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.claim(id(2), site(64, ALEX), 0, NOTHING_STANDS);
        assertThat(book.claim(id(3), site(128, ALEX), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_FOR_OWNER);

        book.claim(id(4), site(192, BEA), 0, NOTHING_STANDS);
        assertThat(book.claim(id(5), site(256, new UUID(3, 3)), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_FOR_VILLAGE);

        var elsewhere = new ContractBook(new ContractBook.Limits(9, 9, 2));
        elsewhere.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        elsewhere.claim(id(2), site(5, BEA), 0, NOTHING_STANDS);
        assertThat(elsewhere.claim(id(3), site(9, new UUID(3, 3)), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_IN_CHUNK);
        assertThat(elsewhere.claim(id(4), site(40, new UUID(3, 3)), 0, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
    }

    @Test
    void breaking_a_contract_suspends_it_and_frees_its_place_under_the_limits() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.claim(id(2), site(64, ALEX), 0, NOTHING_STANDS);

        book.suspend(id(1), site(0, ALEX), 3);

        assertThat(book.terms(id(1)).suspended()).isTrue();
        assertThat(book.claim(id(3), site(128, ALEX), 3, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
    }

    @Test
    void suspending_from_the_wrong_place_changes_nothing() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);

        book.suspend(id(1), site(100, ALEX), 3);

        assertThat(book.terms(id(1)).suspended()).isFalse();
    }

    @Test
    void a_broken_contract_placed_again_recovers_its_xp_and_its_lease() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.update(id(1), book.terms(id(1)).withXp(80).paidUntil(20));
        book.suspend(id(1), site(0, ALEX), 5);

        assertThat(book.claim(id(1), site(300, ALEX), 9, EVERYTHING_STANDS)).isEqualTo(ContractBook.Claim.RECOVERED);

        var terms = book.terms(id(1));
        assertThat(terms.suspended()).isFalse();
        assertThat(terms.xp()).isEqualTo(80);
        assertThat(terms.paidUntilDay()).isEqualTo(20);
        assertThat(book.find(id(1)).orElseThrow().pos().x()).isEqualTo(300);
    }

    @Test
    void a_copy_of_a_recovered_contract_is_still_a_copy() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.suspend(id(1), site(0, ALEX), 1);
        book.claim(id(1), site(50, ALEX), 2, NOTHING_STANDS);

        assertThat(book.claim(id(1), site(90, ALEX), 2, EVERYTHING_STANDS)).isEqualTo(ContractBook.Claim.DUPLICATE);
    }

    @Test
    void a_recovered_contract_still_has_to_fit_under_the_limits() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.suspend(id(1), site(0, ALEX), 1);
        book.claim(id(2), site(64, ALEX), 1, NOTHING_STANDS);
        book.claim(id(3), site(128, ALEX), 1, NOTHING_STANDS);

        assertThat(book.claim(id(1), site(200, ALEX), 2, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_FOR_OWNER);
        assertThat(book.terms(id(1)).suspended()).isTrue();
    }

    @Test
    void a_contract_suspended_too_long_is_forgotten() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.suspend(id(1), site(0, ALEX), 10);

        book.forgetStale(10 + ContractBook.SUSPENDED_DAYS);
        assertThat(book.find(id(1))).isPresent();

        book.forgetStale(11 + ContractBook.SUSPENDED_DAYS);
        assertThat(book.find(id(1))).isEmpty();
        assertThat(book.claim(id(1), site(0, ALEX), 40, NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
        assertThat(book.terms(id(1)).xp()).isZero();
    }

    @Test
    void a_new_contract_starts_with_a_paid_week_and_no_xp() {
        book.claim(id(1), site(0, ALEX), 12, NOTHING_STANDS);

        assertThat(book.terms(id(1))).isEqualTo(new ContractTerms(0, 12 + ContractLease.DAYS, ContractTerms.ACTIVE));
    }

    @Test
    void terms_survive_a_restore() {
        book.claim(id(1), site(0, ALEX), 0, NOTHING_STANDS);
        book.update(id(1), book.terms(id(1)).withXp(33));
        var copy = new ContractBook(ContractBook.Limits.DEFAULT);

        copy.restore(book.sites(), book.terms());

        assertThat(copy.terms(id(1)).xp()).isEqualTo(33);
    }
}
