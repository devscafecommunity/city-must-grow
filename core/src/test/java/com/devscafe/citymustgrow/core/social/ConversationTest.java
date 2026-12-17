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
        assertThat(say(0, Topic.RUMOURS, known).key()).isEqualTo("citymustgrow.talk.rumours.stranger");
        var told = say(20, Topic.RUMOURS, known);
        assertThat(told.key()).isEqualTo("citymustgrow.talk.rumours.capital");
        assertThat(told.args()).containsExactly(Line.Part.text("Vila Nova"));
        assertThat(say(20, Topic.RUMOURS, facts()).key()).isEqualTo("citymustgrow.talk.rumours.none");
    }

    @Test
    void work_has_words_for_each_trade_and_a_generic_line() {
        var line = say(0, Topic.WORK, facts());
        assertThat(line.key()).isEqualTo("citymustgrow.talk.work.minecraft.farmer");
        assertThat(line.fallback()).isEqualTo("citymustgrow.talk.work.generic");
        var guard = new Facts("Ribeira", Optional.of(ResourceId.parse("citymustgrow:guard")), true, 0, false, Optional.empty(),
                0, List.of(), List.of(), List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty());
        assertThat(say(0, Topic.WORK, guard).key()).isEqualTo("citymustgrow.talk.work.serving");
    }

    @Test
    void family_tells_of_spouse_and_children() {
        var married = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.of("Ana Silva"), 2, List.of(), List.of(),
                List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty());
        var line = say(0, Topic.FAMILY, married);
        assertThat(line.key()).isEqualTo("citymustgrow.talk.family.married_children");
        assertThat(line.args()).containsExactly(Line.Part.text("Ana Silva"), Line.Part.number(2));
        assertThat(say(0, Topic.FAMILY, facts()).key()).isEqualTo("citymustgrow.talk.family.alone");
    }

    @Test
    void the_village_is_hungry_or_doing_well() {
        var hungry = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.empty(), 0, List.of(), List.of(),
                List.of(), 0, 0, 20, true, Optional.empty(), Optional.empty());
        assertThat(say(0, Topic.VILLAGE, hungry).key()).isEqualTo("citymustgrow.talk.village.hungry");
        assertThat(say(0, Topic.VILLAGE, facts()).key()).isEqualTo("citymustgrow.talk.village.good");
    }

    @Test
    void a_favour_is_asked_for_what_the_village_lacks_and_then_reminded() {
        var lacking = new Facts("Ribeira", Optional.empty(), false, 0, false, Optional.empty(), 0, List.of(), List.of(),
                List.of(), 0, 0, 50, false, Optional.empty(), Optional.of(new Need(PLANKS, 200)));
        var answer = Conversation.answer(PERSON, at(0), Topic.FAVOUR, lacking, Optional.empty(), 10);
        assertThat(answer.line().key()).isEqualTo("citymustgrow.talk.favour.ask");
        var favour = answer.asked().orElseThrow();
        assertThat(favour.wanted()).isEqualTo(Conversation.MOST_ASKED);

        var reminded = Conversation.answer(PERSON, at(0), Topic.FAVOUR, lacking, Optional.of(favour.bringing(2)), 11);
        assertThat(reminded.line().key()).isEqualTo("citymustgrow.talk.favour.open");
        assertThat(reminded.line().args().getFirst().amount()).isEqualTo(Conversation.MOST_ASKED - 2L);
        assertThat(reminded.asked()).isEmpty();
        assertThat(say(0, Topic.FAVOUR, facts()).key()).isEqualTo("citymustgrow.talk.favour.none");
    }

    @Test
    void greetings_and_talk_overheard_follow_the_relation() {
        assertThat(Ambient.greeting(PERSON, Band.FRIEND, Ambient.Time.MORNING, "Steve", 3))
                .isEqualTo(Line.of("citymustgrow.greet.friend.morning", Line.Part.text("Steve")));
        assertThat(Ambient.greeting(PERSON, Band.NEUTRAL, Ambient.Time.NIGHT, "Steve", 3).key())
                .isEqualTo("citymustgrow.greet.neutral.night");
        assertThat(Ambient.greeting(PERSON, Band.HOSTILE, Ambient.Time.DAY, "Steve", 3).key()).startsWith("citymustgrow.greet.hostile.");
        assertThat(Ambient.Time.of(0)).isEqualTo(Ambient.Time.MORNING);
        assertThat(Ambient.Time.of(6_000)).isEqualTo(Ambient.Time.DAY);
        assertThat(Ambient.Time.of(12_000)).isEqualTo(Ambient.Time.EVENING);
        assertThat(Ambient.Time.of(18_000)).isEqualTo(Ambient.Time.NIGHT);

        var keys = new java.util.TreeSet<String>();
        for (long day = 0; day < 40; day++) {
            keys.add(Ambient.overheard(PERSON, "Ana", "Rui", Band.HOSTILE, "Steve",
                    List.of(new Chronicle.Entry(day, "born", 1)), day).key());
        }
        assertThat(keys).contains("citymustgrow.gossip.news", "citymustgrow.gossip.player.bad")
                .noneMatch(key -> key.equals("citymustgrow.gossip.player.good"));
    }
}
