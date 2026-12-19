package com.devscafe.citymustgrow.client.tavern;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.TavernView;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The words of the tavern's screen: one lang key per verdict, skills and ways joined in order. */
class TavernWordsTest {

    private static TavernView.Hero hero(List<String> likes, List<String> dislikes) {
        return new TavernView.Hero("osk", "Osk", "citymustgrow:taiga", "citymustgrow:troop/taiga/man_at_arms",
                new Face("troop/taiga/man_at_arms", new UUID(1, 1), ActorView.Sex.MAN), Gear.NONE, 3,
                List.of(new TavernView.Skill("combat", 10), new TavernView.Skill("riding", 3)), List.of("gruff", "brave"), 60, 4, 3,
                likes, dislikes, TavernView.Verdict.OK);
    }

    @Test
    void every_verdict_has_its_own_key() {
        assertThat(TavernWords.key(TavernView.Verdict.WITH_YOU)).isEqualTo("citymustgrow.tavern.verdict.with_you");
        assertThat(java.util.Arrays.stream(TavernView.Verdict.values()).map(TavernWords::key).distinct().count())
                .isEqualTo(TavernView.Verdict.values().length);
        assertThat(TavernWords.why(TavernView.Verdict.PURSE).getString()).isEqualTo("citymustgrow.tavern.verdict.purse");
    }

    @Test
    void skills_are_joined_in_order_by_the_sheets_names() {
        var line = TavernWords.skills(hero(List.of(), List.of()).skills()).getString();
        assertThat(line).isEqualTo("citymustgrow.tavern.skill" + TavernWords.SEPARATOR + "citymustgrow.tavern.skill");
        assertThat(TavernWords.skills(List.of()).getString()).isEmpty();
    }

    @Test
    void ways_say_whom_they_like_and_dislike_only_when_there_is_someone() {
        assertThat(TavernWords.ways(hero(List.of(), List.of())).getString())
                .isEqualTo("citymustgrow.companion.trait.gruff, citymustgrow.companion.trait.brave");
        assertThat(TavernWords.ways(hero(List.of("Zarifa"), List.of("Mirela"))).getString())
                .contains(TavernWords.SEPARATOR + "citymustgrow.tavern.likes")
                .contains(TavernWords.SEPARATOR + "citymustgrow.tavern.dislikes");
    }
}
