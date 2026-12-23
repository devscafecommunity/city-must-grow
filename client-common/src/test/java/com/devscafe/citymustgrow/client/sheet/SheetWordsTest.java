package com.devscafe.citymustgrow.client.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import org.junit.jupiter.api.Test;

class SheetWordsTest {

    @Test
    void amounts_read_in_their_unit() {
        assertThat(SheetWords.amount(PlayerSheetView.Unit.PERCENT, 10)).isEqualTo("10%");
        assertThat(SheetWords.amount(PlayerSheetView.Unit.POINTS, 4)).isEqualTo("4");
        assertThat(SheetWords.amount(PlayerSheetView.Unit.BASIS_POINTS, 150)).isEqualTo("1.5%");
        assertThat(SheetWords.amount(PlayerSheetView.Unit.BASIS_POINTS, 100)).isEqualTo("1%");
        assertThat(SheetWords.amount(PlayerSheetView.Unit.BASIS_POINTS, 50)).isEqualTo("0.5%");
        assertThat(SheetWords.amount(PlayerSheetView.Unit.BASIS_POINTS, 125)).isEqualTo("1.25%");
    }

    @Test
    void a_skills_gauge_is_the_share_of_its_level_done_and_full_at_the_top() {
        assertThat(SheetWords.fraction(new PlayerSheetView.SkillLine("combat", 2, 650, 150, 400, 0))).isEqualTo(150 / 400.0);
        assertThat(SheetWords.fraction(new PlayerSheetView.SkillLine("combat", 20, 23_000, 0, 0, 0))).isEqualTo(1.0);
    }

    @Test
    void a_crafts_statistic_reads_as_the_craft_and_the_rank_held_in_it() {
        assertThat(SheetWords.statKey("traded")).isEqualTo("citymustgrow.sheet.stat.traded");
        assertThat(SheetWords.rankKey(new PlayerSheetView.Stat("traded", 2))).isEmpty();
        assertThat(SheetWords.statKey("craft.smith")).isEqualTo("citymustgrow.apprentice.smith.name");
        assertThat(SheetWords.rankKey(new PlayerSheetView.Stat("craft.smith", 1))).contains("citymustgrow.apprentice.rank.apprentice");
        assertThat(SheetWords.rankKey(new PlayerSheetView.Stat("craft.smith", 2))).contains("citymustgrow.apprentice.rank.journeyman");
        assertThat(SheetWords.rankKey(new PlayerSheetView.Stat("craft.smith", 3))).contains("citymustgrow.apprentice.rank.master");
        assertThat(SheetWords.rankKey(new PlayerSheetView.Stat("craft.smith", 9))).contains("citymustgrow.apprentice.rank.master");
    }
}
