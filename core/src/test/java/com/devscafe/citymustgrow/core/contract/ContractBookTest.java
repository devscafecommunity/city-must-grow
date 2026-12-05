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
        assertThat(book.claim(id(1), site(0, ALEX), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
        assertThat(book.claim(id(1), site(0, ALEX), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
        assertThat(book.sites()).hasSize(1);
    }

    @Test
    void a_copy_of_a_contract_that_still_stands_elsewhere_is_refused() {
        book.claim(id(1), site(0, ALEX), NOTHING_STANDS);

        assertThat(book.claim(id(1), site(100, ALEX), EVERYTHING_STANDS)).isEqualTo(ContractBook.Claim.DUPLICATE);
        assertThat(book.find(id(1)).orElseThrow().pos().x()).isZero();
    }

    @Test
    void a_moved_contract_is_the_same_one() {
        book.claim(id(1), site(0, ALEX), NOTHING_STANDS);

        assertThat(book.claim(id(1), site(100, ALEX), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.MOVED);
        assertThat(book.find(id(1)).orElseThrow().pos().x()).isEqualTo(100);
    }

    @Test
    void an_owner_a_village_and_a_chunk_have_their_limits() {
        book.claim(id(1), site(0, ALEX), NOTHING_STANDS);
        book.claim(id(2), site(64, ALEX), NOTHING_STANDS);
        assertThat(book.claim(id(3), site(128, ALEX), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_FOR_OWNER);

        book.claim(id(4), site(192, BEA), NOTHING_STANDS);
        assertThat(book.claim(id(5), site(256, new UUID(3, 3)), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_FOR_VILLAGE);

        var elsewhere = new ContractBook(new ContractBook.Limits(9, 9, 2));
        elsewhere.claim(id(1), site(0, ALEX), NOTHING_STANDS);
        elsewhere.claim(id(2), site(5, BEA), NOTHING_STANDS);
        assertThat(elsewhere.claim(id(3), site(9, new UUID(3, 3)), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.TOO_MANY_IN_CHUNK);
        assertThat(elsewhere.claim(id(4), site(40, new UUID(3, 3)), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
    }

    @Test
    void breaking_a_contract_frees_its_id_and_its_place_under_the_limits() {
        book.claim(id(1), site(0, ALEX), NOTHING_STANDS);
        book.claim(id(2), site(64, ALEX), NOTHING_STANDS);

        book.release(id(1), site(0, ALEX));

        assertThat(book.claim(id(3), site(128, ALEX), NOTHING_STANDS)).isEqualTo(ContractBook.Claim.OK);
    }

    @Test
    void releasing_from_the_wrong_place_changes_nothing() {
        book.claim(id(1), site(0, ALEX), NOTHING_STANDS);

        book.release(id(1), site(100, ALEX));

        assertThat(book.sites()).hasSize(1);
    }
}
