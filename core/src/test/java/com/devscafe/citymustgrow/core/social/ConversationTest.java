package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.social.Conversation.Facts;
import com.devscafe.citymustgrow.core.social.Conversation.Need;
import com.devscafe.citymustgrow.core.social.Conversation.Rumour;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConversationTest {

    private static final InhabitantId PERSON = new InhabitantId(new UUID(5, 6));
    private static final ResourceId FARMER = ResourceId.parse("minecraft:farmer");
    private static final ResourceId PLANKS = ResourceId.parse("minecraft:oak_planks");

    private static Facts facts() {
        return new Facts("Ribeira", Optional.of(FARMER), false, 2, false, Optional.empty(), 0, List.of(),
                List.of(new Chronicle.Entry(9, "born", 2)), List.of(), 0, 0, 80, false, Optional.empty(), Optional.empty());
    }

    private static Relation at(int value) {
        return new Relation(value, -1, -1, 0);
    }

    private static Line say(int relation, Topic topic, Facts facts) {
        return Conversation.answer(PERSON, at(relation), topic, facts, Optional.empty(), 10).line();
    }

    @Test
    void the_hostile_will_not_talk_and_the_wary_say_nothing_personal() {
        for (var topic : Topic.values()) {
            assertThat(say(-80, topic, facts()).key()).startsWith("citymustgrow.talk.refuse.");
        }
        assertThat(say(-20, Topic.FAMILY, facts()).key()).startsWith("citymustgrow.talk.curt.");
        assertThat(say(-20, Topic.FAVOUR, facts()).key()).startsWith("citymustgrow.talk.curt.");
        assertThat(say(-20, Topic.NEWS, facts()).key()).startsWith("citymustgrow.talk.news.");
    }

    @Test
    void news_is_the_village_chronicle_while_it_is_recent() {
        var line = say(0, Topic.NEWS, facts());
        assertThat(line.args()).containsExactly(new Line.Part(Line.Kind.CHRONICLE, "born", 2));
        var stale = Conversation.answer(PERSON, at(0), Topic.NEWS, facts(), Optional.empty(), 9 + Conversation.NEWS_DAYS + 1);
        assertThat(stale.line().key()).startsWith("citymustgrow.talk.news.none.");
    }

    @Test
    void the_same_question_on_the_same_day_has_the_same_answer() {
        assertThat(say(0, Topic.NEWS, facts())).isEqualTo(say(0, Topic.NEWS, facts()));
    }

    @Test
    void rumours_are_for_friends() {
        var known = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.empty(), 0, List.of(), List.of(),
                List.of(new Rumour("Vila Nova", 6, true)), 0, 0, 50, false, Optional.empty(), Optional.empty());
        assertThat(say(0, Topic.RUMOURS, known).key()).startsWith("citymustgrow.talk.rumours.stranger.");
        var told = say(20, Topic.RUMOURS, known);
        assertThat(told.key()).startsWith("citymustgrow.talk.rumours.capital.");
        assertThat(told.args()).containsExactly(Line.Part.text("Vila Nova"));
        assertThat(say(20, Topic.RUMOURS, facts()).key()).startsWith("citymustgrow.talk.rumours.none.");
    }

    @Test
    void work_has_words_for_each_trade_and_a_generic_line() {
        var line = say(0, Topic.WORK, facts());
        assertThat(line.key()).startsWith("citymustgrow.talk.work.minecraft.farmer.");
        assertThat(line.fallback()).startsWith("citymustgrow.talk.work.generic.");
        var guard = new Facts("Ribeira", Optional.of(ResourceId.parse("citymustgrow:guard")), true, 0, false, Optional.empty(),
                0, List.of(), List.of(), List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty());
        var serving = say(0, Topic.WORK, guard);
        assertThat(serving.key()).startsWith("citymustgrow.talk.work.office.citymustgrow.guard.");
        assertThat(serving.fallback()).startsWith("citymustgrow.talk.work.serving.");
    }

    @Test
    void family_tells_of_spouse_and_children() {
        var married = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.of("Ana Silva"), 2, List.of(), List.of(),
                List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty());
        var line = say(0, Topic.FAMILY, married);
        assertThat(line.key()).startsWith("citymustgrow.talk.family.married_children.");
        assertThat(line.args()).containsExactly(Line.Part.text("Ana Silva"), Line.Part.number(2));
        assertThat(say(0, Topic.FAMILY, facts()).key()).startsWith("citymustgrow.talk.family.alone.");
    }

    @Test
    void the_village_is_hungry_or_doing_well() {
        var hungry = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.empty(), 0, List.of(), List.of(),
                List.of(), 0, 0, 20, true, Optional.empty(), Optional.empty());
        assertThat(say(0, Topic.VILLAGE, hungry).key()).startsWith("citymustgrow.talk.village.hungry.");
        assertThat(say(0, Topic.VILLAGE, facts()).key()).startsWith("citymustgrow.talk.village.good.");
    }

    @Test
    void a_favour_is_asked_for_what_the_village_lacks_and_then_reminded() {
        var lacking = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.empty(), 0, List.of(), List.of(),
                List.of(), 0, 0, 50, false, Optional.empty(), Optional.of(new Need(PLANKS, 200)));
        var answer = Conversation.answer(PERSON, at(0), Topic.FAVOUR, lacking, Optional.empty(), 10);
        assertThat(answer.line().key()).startsWith("citymustgrow.talk.favour.ask.");
        var favour = answer.asked().orElseThrow();
        assertThat(favour.wanted()).isEqualTo(Conversation.MOST_ASKED);

        var reminded = Conversation.answer(PERSON, at(0), Topic.FAVOUR, lacking, Optional.of(favour.bringing(2)), 11);
        assertThat(reminded.line().key()).startsWith("citymustgrow.talk.favour.open.");
        assertThat(reminded.line().args().getFirst().amount()).isEqualTo(Conversation.MOST_ASKED - 2L);
        assertThat(reminded.asked()).isEmpty();
        assertThat(say(0, Topic.FAVOUR, facts()).key()).startsWith("citymustgrow.talk.favour.none.");
    }

    @Test
    void greetings_follow_the_relation_the_temper_and_the_mood() {
        var temper = Temper.of(PERSON).key();
        assertThat(Ambient.greeting(PERSON, Band.FRIEND, Ambient.Time.MORNING, Mood.CALM, "Steve", 3).key())
                .startsWith("citymustgrow.greet.friend.morning.");
        assertThat(Ambient.greeting(PERSON, Band.FRIEND, Ambient.Time.MORNING, Mood.CALM, "Steve", 3).args())
                .containsExactly(Line.Part.text("Steve"));
        assertThat(Ambient.greeting(PERSON, Band.NEUTRAL, Ambient.Time.NIGHT, Mood.CALM, "Steve", 3).key())
                .isEqualTo("citymustgrow.greet." + temper + ".night");
        assertThat(Ambient.greeting(PERSON, Band.HOSTILE, Ambient.Time.DAY, Mood.CALM, "Steve", 3).key())
                .startsWith("citymustgrow.greet.hostile.");
        var mourning = new java.util.TreeSet<String>();
        for (long day = 0; day < 30; day++) {
            mourning.add(Ambient.greeting(PERSON, Band.NEUTRAL, Ambient.Time.DAY, Mood.MOURNING, "Steve", day).key());
        }
        assertThat(mourning).anyMatch(key -> key.startsWith("citymustgrow.greet.mood.mourning."))
                .anyMatch(key -> key.equals("citymustgrow.greet." + temper + ".day"));
        assertThat(Ambient.Time.of(0)).isEqualTo(Ambient.Time.MORNING);
        assertThat(Ambient.Time.of(6_000)).isEqualTo(Ambient.Time.DAY);
        assertThat(Ambient.Time.of(12_000)).isEqualTo(Ambient.Time.EVENING);
        assertThat(Ambient.Time.of(18_000)).isEqualTo(Ambient.Time.NIGHT);
    }

    @Test
    void a_temper_is_for_life_and_the_village_has_all_of_them() {
        assertThat(Temper.of(PERSON)).isEqualTo(Temper.of(new InhabitantId(new UUID(5, 6))));
        var tempers = java.util.EnumSet.noneOf(Temper.class);
        for (int i = 0; i < 200; i++) {
            tempers.add(Temper.of(new InhabitantId(new UUID(i * 7919L, i * 104729L))));
        }
        assertThat(tempers).containsExactlyInAnyOrder(Temper.values());
    }

    @Test
    void the_mood_puts_grief_before_hunger_and_hunger_before_fear() {
        assertThat(Mood.of(true, 3, 1, 90)).isEqualTo(Mood.MOURNING);
        assertThat(Mood.of(true, 3, 0, 90)).isEqualTo(Mood.HUNGRY);
        assertThat(Mood.of(false, 3, 0, 90)).isEqualTo(Mood.AFRAID);
        assertThat(Mood.of(false, 0, 0, 90)).isEqualTo(Mood.THRIVING);
        assertThat(Mood.of(false, 0, 0, 30)).isEqualTo(Mood.CALM);
    }

    private static Ambient.Scene scene(Band band, Ambient.Kin kin, Mood mood, long moment) {
        return new Ambient.Scene(new Ambient.Voice(PERSON, "Ana", Optional.of(FARMER)),
                new Ambient.Voice(new InhabitantId(new UUID(7, 8)), "Rui", Optional.empty()), kin, band, "Steve",
                List.of(new Chronicle.Entry(9, "born", 1)), mood, Optional.empty(), Ambient.Time.DAY, 10, moment);
    }

    @Test
    void two_people_overheard_say_something_and_answer_it() {
        var talk = Ambient.exchange(scene(Band.NEUTRAL, Ambient.Kin.NONE, Mood.CALM, 0)).lines();
        assertThat(talk).hasSize(2);
        assertThat(talk.getFirst().key()).startsWith("citymustgrow.gossip.").endsWith(".a");
        assertThat(talk.getLast().key()).isEqualTo(talk.getFirst().key().replaceAll("\\.a$", ".b"));
        assertThat(talk.getFirst().args().subList(0, 2)).containsExactly(Line.Part.text("Ana"), Line.Part.text("Rui"));
        assertThat(talk.getLast().args().subList(0, 2)).containsExactly(Line.Part.text("Rui"), Line.Part.text("Ana"));
        assertThat(Ambient.exchange(scene(Band.NEUTRAL, Ambient.Kin.NONE, Mood.CALM, 0)).lines()).isEqualTo(talk);
    }

    @Test
    void what_is_overheard_follows_the_player_the_family_and_the_mood() {
        var hostile = subjects(Band.HOSTILE, Ambient.Kin.SPOUSES, Mood.HUNGRY);
        assertThat(hostile).contains("news", "player.bad", "kin.spouses", "mood.hungry", "work", "time.day")
                .doesNotContain("player.good", "kin.parent", "mood.afraid");
        assertThat(subjects(Band.FRIEND, Ambient.Kin.PARENT, Mood.CALM)).contains("player.good", "kin.parent")
                .doesNotContain("player.bad", "kin.spouses", "mood.hungry");
    }

    /** What the two talk about over many moments: the key without its prefix and its variant. */
    private static java.util.Set<String> subjects(Band band, Ambient.Kin kin, Mood mood) {
        var subjects = new java.util.TreeSet<String>();
        for (long moment = 0; moment < 300; moment++) {
            var key = Ambient.exchange(scene(band, kin, mood, moment)).lines().getFirst().key();
            subjects.add(key.substring("citymustgrow.gossip.".length()).replaceAll("\\.\\d+\\.a$", ""));
        }
        return subjects;
    }

    @Test
    void a_confidant_tells_secrets_and_gifts_are_thanked_in_many_ways() {
        var keys = new java.util.TreeSet<String>();
        for (long day = 0; day < 60; day++) {
            keys.add(Conversation.answer(PERSON, at(90), Topic.VILLAGE, facts(), Optional.empty(), day).line().key());
            keys.add(Conversation.gift(PERSON, Conversation.Gift.LOVED, Optional.of(PLANKS), day).key());
        }
        assertThat(keys).anyMatch(key -> key.startsWith("citymustgrow.talk.confide."));
        assertThat(keys.stream().filter(key -> key.startsWith("citymustgrow.talk.gift.loved.")).count()).isGreaterThan(1);
    }
}
