package com.devscafe.citymustgrow.client.census;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.CensusPanel;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import java.util.List;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class CensusScreenTest {

    private static final CensusPanel.Person FARMER =
            new CensusPanel.Person(1, "Ana Reis", "minecraft:farmer", false, 2, false, "work", true, 100);
    private static final CensusPanel.Person HURT_GUARD =
            new CensusPanel.Person(2, "Rui Reis", "citymustgrow:guard", true, 0, false, "serve", false, 40);
    private static final CensusPanel.Person HOMELESS =
            new CensusPanel.Person(3, "Duarte Lopes", "", false, 0, false, "idle", false, 100);
    private static final CensusPanel.Person AWAY =
            new CensusPanel.Person(-1, "Inês Lopes", "", false, 0, true, "", false, 100);
    private static final CensusPanel PANEL = new CensusPanel("Pedra Alta", 6, 5, 3, 1,
            List.of(FARMER, HURT_GUARD, HOMELESS, AWAY), new MarketOffer.Anchor(0, 64, 0, 8));

    @Test
    void the_job_filter_offers_everyone_then_each_job_then_none() {
        assertThat(CensusScreen.jobs(PANEL)).containsExactly(CensusScreen.ANY, "citymustgrow:guard", "minecraft:farmer", "");
    }

    @Test
    void filters_narrow_the_list_by_job_hurt_bed_and_name() {
        assertThat(CensusScreen.shown(PANEL, CensusScreen.ANY, false, false, "")).containsExactly(FARMER, HURT_GUARD, HOMELESS, AWAY);
        assertThat(CensusScreen.shown(PANEL, "minecraft:farmer", false, false, "")).containsExactly(FARMER);
        assertThat(CensusScreen.shown(PANEL, "", false, false, "")).containsExactly(HOMELESS, AWAY);
        assertThat(CensusScreen.shown(PANEL, CensusScreen.ANY, true, false, "")).containsExactly(HURT_GUARD);
        assertThat(CensusScreen.shown(PANEL, CensusScreen.ANY, false, true, ""))
                .as("only a villager near can be told to have no bed; one serving sleeps where its office is")
                .containsExactly(HOMELESS);
        assertThat(CensusScreen.shown(PANEL, CensusScreen.ANY, false, false, " lopes")).containsExactly(HOMELESS, AWAY);
    }

    @Test
    void a_person_reads_as_their_job_and_what_they_are_at() {
        assertThat(key(CensusScreen.job(FARMER))).isEqualTo("citymustgrow.census.job_level");
        assertThat(key(CensusScreen.job(AWAY))).isEqualTo("citymustgrow.census.child");
        assertThat(key(CensusScreen.job(HOMELESS))).isEqualTo("citymustgrow.census.no_job");
        assertThat(key(CensusScreen.doing(FARMER))).isEqualTo("citymustgrow.villager.activity.work");
        assertThat(key(CensusScreen.doing(HOMELESS))).isEqualTo("citymustgrow.census.homeless_doing");
        assertThat(key(CensusScreen.doing(HURT_GUARD))).isEqualTo("citymustgrow.villager.activity.serve");
        assertThat(key(CensusScreen.doing(AWAY))).isEqualTo("citymustgrow.census.away");
    }

    private static String key(net.minecraft.network.chat.Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getKey() : text.getString();
    }
}
