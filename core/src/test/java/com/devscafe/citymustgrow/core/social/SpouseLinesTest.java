package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Wedding;
import com.devscafe.citymustgrow.core.village.Wedding.Fate;
import com.devscafe.citymustgrow.core.village.Wedding.Kind;
import com.devscafe.citymustgrow.core.village.Wedding.Tale;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The player's spouse speaks of the marriage by its kind and how it fares (decision
 * vida-social-e-gente-propria §8.8), and the village tells of couples away and of marriages with
 * another village (§8.7).
 */
class SpouseLinesTest {

    private static final InhabitantId PERSON = new InhabitantId(new UUID(5, 6));

    private static Conversation.Facts facts(Wedding.Told told) {
        return new Conversation.Facts("Ribeira", Optional.empty(), false, 1, false, Optional.of("Rui"), 0, List.of(),
                List.<Chronicle.Entry>of(), List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty(), List.of(),
                Conversation.Routine.FREE, List.of(told), Optional.of(told));
    }

    @Test
    void how_a_spouse_feels_follows_the_kind_and_the_fate() {
        assertThat(new Conversation.Wedded(Kind.ARRANGED, Fate.HAPPY, Optional.of(Tale.GREW_FOND), Optional.empty()).how())
                .isEqualTo("grew_fond");
        assertThat(new Conversation.Wedded(Kind.ARRANGED, Fate.CONTENT, Optional.empty(), Optional.empty()).how()).isEqualTo("warming");
        assertThat(new Conversation.Wedded(Kind.CONVENIENCE, Fate.UNHAPPY, Optional.of(Tale.COLD), Optional.empty()).how())
                .isEqualTo("cold");
        assertThat(new Conversation.Wedded(Kind.VILLAGE, Fate.UNHAPPY, Optional.of(Tale.SOURED), Optional.empty()).how())
                .isEqualTo("soured");
        assertThat(new Conversation.Wedded(Kind.NOBLE, Fate.HAPPY, Optional.empty(), Optional.empty()).how()).isEqualTo("happy");
        assertThat(new Conversation.Wedded(Kind.ELOPEMENT, Fate.HAPPY, Optional.of(Tale.ESTRANGED), Optional.empty()).how())
                .isEqualTo("estranged");
        assertThat(new Conversation.Wedded(Kind.ELOPEMENT, Fate.CONTENT, Optional.of(Tale.FORGIVEN), Optional.empty()).how())
                .isEqualTo("forgiven");
    }

    @Test
    void the_register_tells_how_the_marriage_fares() {
        var player = new InhabitantId(new UUID(9, 9));
        var cold = new Wedding(PERSON, "Ana", player, "Steve", Kind.ARRANGED, 0, -40, true, -1);
        var wedded = Conversation.Wedded.of(cold, 1, Optional.empty());
        assertThat(wedded.fate()).isEqualTo(Fate.UNHAPPY);
        assertThat(Conversation.spouse(PERSON, wedded, 1).key()).startsWith("citymustgrow.talk.spouse.arranged.cold.");
    }

    @Test
    void a_spouse_speaks_of_the_marriage_in_several_ways_and_remembers_the_one_lost() {
        var keys = new TreeSet<String>();
        boolean memory = false;
        var remarried = new Conversation.Wedded(Kind.REMARRIAGE, Fate.CONTENT, Optional.empty(), Optional.of("Inês"));
        for (long day = 0; day < 40; day++) {
            var line = Conversation.spouse(PERSON, remarried, day);
            keys.add(line.key());
            if (line.key().startsWith("citymustgrow.talk.spouse.remarriage.memory.")) {
                memory = true;
                assertThat(line.args()).containsExactly(Line.Part.text("Inês"));
            } else {
                assertThat(line.key()).startsWith("citymustgrow.talk.spouse.remarriage.content.");
            }
        }
        assertThat(memory).isTrue();
        assertThat(keys.size()).isGreaterThanOrEqualTo(4);
        var noOneLost = new Conversation.Wedded(Kind.REMARRIAGE, Fate.HAPPY, Optional.empty(), Optional.empty());
        for (long day = 0; day < 20; day++) {
            assertThat(Conversation.spouse(PERSON, noOneLost, day).key()).startsWith("citymustgrow.talk.spouse.remarriage.happy.");
        }
    }

    @Test
    void asked_of_the_family_the_spouse_mostly_speaks_of_the_marriage() {
        var wedded = new Conversation.Wedded(Kind.ELOPEMENT, Fate.HAPPY, Optional.of(Tale.ESTRANGED), Optional.empty());
        var told = new Wedding.Told("Ana", "Steve", Kind.ELOPEMENT, Optional.of(Tale.ESTRANGED), false, true);
        int spoken = 0;
        for (long day = 0; day < 40; day++) {
            var key = Conversation.encounter(PERSON, new Relation(10, -1, -1, 0), Ties.NONE, Conversation.Topic.FAMILY, facts(told),
                    Optional.empty(), day, true, Optional.of(wedded)).line().key();
            assertThat(key).matches("citymustgrow\\.talk\\.(spouse\\.elopement\\.estranged|family\\.wed)\\.\\d");
            spoken += key.startsWith("citymustgrow.talk.spouse.") ? 1 : 0;
        }
        assertThat(spoken).isGreaterThan(20);
    }

    @Test
    void an_unhappy_spouse_greets_coolly_now_and_then() {
        int cold = 0;
        for (long day = 0; day < 40; day++) {
            for (var time : Ambient.Time.values()) {
                cold += Ambient.spouseGreeting(PERSON, time, "Steve", day, Fate.UNHAPPY).key().startsWith("citymustgrow.greet.spouse.cold.") ? 1 : 0;
                assertThat(Ambient.spouseGreeting(PERSON, time, "Steve", day, Fate.HAPPY).key()).doesNotContain(".cold.");
            }
        }
        assertThat(cold).isBetween(20, 140);
    }

    @Test
    void the_village_talks_of_a_couple_still_away_and_of_a_marriage_with_another_village() {
        var away = new Wedding.Told("Ana", "Rui", Kind.ELOPEMENT, Optional.of(Tale.ESTRANGED), false, false, true, "");
        var abroad = new Wedding.Told("Eva", "Tó", Kind.VILLAGE, Optional.empty(), true, false, false, "Sé");
        boolean awayNews = false;
        boolean abroadNews = false;
        for (long day = 0; day < 40; day++) {
            var said = Conversation.answer(PERSON, new Relation(50, -1, -1, 0), Conversation.Topic.NEWS, facts(away), Optional.empty(), day)
                    .line();
            if (said.key().startsWith("citymustgrow.talk.wedding.away.")) {
                awayNews = true;
                assertThat(said.args()).containsExactly(Line.Part.text("Ana"), Line.Part.text("Rui"));
            }
            said = Conversation.answer(PERSON, new Relation(50, -1, -1, 0), Conversation.Topic.NEWS, facts(abroad), Optional.empty(), day)
                    .line();
            if (said.key().startsWith("citymustgrow.talk.wedding.abroad.")) {
                abroadNews = true;
                assertThat(said.args()).containsExactly(Line.Part.text("Eva"), Line.Part.text("Tó"), Line.Part.text("Sé"));
            }
        }
        assertThat(awayNews).isTrue();
        assertThat(abroadNews).isTrue();
        boolean heard = false;
        for (long moment = 0; moment < 80 && !heard; moment++) {
            var scene = new Ambient.Scene(new Ambient.Voice(PERSON, "Eva", Optional.empty()),
                    new Ambient.Voice(new InhabitantId(new UUID(8, 8)), "Tó", Optional.empty()), Ambient.Kin.NONE, Band.NEUTRAL, "Steve",
                    List.of(), Mood.CALM, Optional.empty(), Ambient.Time.DAY, 3, moment, Optional.empty(), Optional.of(abroad));
            var talk = Ambient.exchange(scene);
            if (talk.lines().getFirst().key().startsWith("citymustgrow.gossip.wedding.abroad.")) {
                heard = true;
                assertThat(talk.lines().getFirst().args()).contains(Line.Part.text("Sé"));
            }
        }
        assertThat(heard).isTrue();
    }
}
