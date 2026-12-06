package com.devscafe.citymustgrow.common.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractTerms;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

class ContractSavedDataTest {

    private static final UUID CONTRACT = new UUID(0, 1);
    private static final ContractBook.Site SITE = new ContractBook.Site("minecraft:overworld", new Position(4, 64, -9),
            new UUID(7, 7), Optional.of(new VillageId(new UUID(3, 3))));

    @Test
    void the_registry_of_ids_survives_an_nbt_round_trip_and_still_refuses_a_copy() {
        var data = new ContractSavedData();
        data.claim(CONTRACT, SITE, 5, ContractBook.Limits.DEFAULT, site -> false);

        var tag = ContractSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var reloaded = ContractSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(reloaded.book().find(CONTRACT)).contains(SITE);
        var elsewhere = new ContractBook.Site("minecraft:overworld", new Position(100, 64, 0), SITE.owner(), SITE.village());
        assertThat(reloaded.claim(CONTRACT, elsewhere, 5, ContractBook.Limits.DEFAULT, site -> true))
                .isEqualTo(ContractBook.Claim.DUPLICATE);
    }

    @Test
    void claiming_marks_the_data_dirty_and_confirming_does_not() {
        var data = new ContractSavedData();

        data.claim(CONTRACT, SITE, 5, ContractBook.Limits.DEFAULT, site -> false);
        assertThat(data.isDirty()).isTrue();
        data.setDirty(false);
        data.claim(CONTRACT, SITE, 5, ContractBook.Limits.DEFAULT, site -> false);

        assertThat(data.isDirty()).isFalse();
    }

    @Test
    void xp_lease_and_suspension_survive_an_nbt_round_trip() {
        var data = new ContractSavedData();
        data.claim(CONTRACT, SITE, 5, ContractBook.Limits.DEFAULT, site -> false);
        data.update(CONTRACT, data.book().terms(CONTRACT).withXp(120).paidUntil(19));
        data.suspend(CONTRACT, SITE, 17);

        var tag = ContractSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var reloaded = ContractSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(reloaded.book().terms(CONTRACT)).isEqualTo(new ContractTerms(120, 19, 17));
        assertThat(reloaded.claim(CONTRACT, SITE, 18, ContractBook.Limits.DEFAULT, site -> true))
                .isEqualTo(ContractBook.Claim.RECOVERED);
    }
}
