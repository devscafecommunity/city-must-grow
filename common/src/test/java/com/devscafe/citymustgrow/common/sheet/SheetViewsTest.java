package com.devscafe.citymustgrow.common.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SheetViewsTest {

    @Test
    void the_crafts_a_player_has_a_rank_in_head_the_statistics_and_nobody_else_has_any() {
        var plain = SheetViews.of("Rita", true, Sheet.NEW, PerkTree.DEFAULT, List.of());
        var smith = SheetViews.of("Rita", true, Sheet.NEW, PerkTree.DEFAULT, List.of(),
                Map.of("smith", Rank.JOURNEYMAN.ordinal(), "baker", Rank.MASTER.ordinal()));

        assertThat(plain.stats()).noneMatch(stat -> stat.key().startsWith(SheetViews.CRAFT));
        assertThat(smith.stats().subList(0, 2)).containsExactly(new PlayerSheetView.Stat("craft.baker", 3),
                new PlayerSheetView.Stat("craft.smith", 2));
        assertThat(smith.stats().subList(2, smith.stats().size())).isEqualTo(plain.stats());
    }
}
