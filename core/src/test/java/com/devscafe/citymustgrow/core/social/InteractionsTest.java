package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.social.Conversation.Facts;
import com.devscafe.citymustgrow.core.social.Conversation.Other;
import com.devscafe.citymustgrow.core.social.Conversation.Routine;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The interactions beyond talk: gestures, memory, keepsakes, routine, bonds, word of mouth. */
class InteractionsTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final ResourceId FARMER = ResourceId.parse("minecraft:farmer");

    /** Someone of {@code temper}: the first id that has it. */
    private static InhabitantId of(Temper temper) {
        for (long i = 0; ; i++) {
            var id = new InhabitantId(new UUID(i, i * 31));
            if (Temper.of(id) == temper) {
                return id;
            }
        }
    }

    private static Relation at(int value) {
        return new Relation(value, -1, -1, 0);
    }

    private static Facts facts(Routine routine, List<Other> others) {
        return new Facts("Ribeira", Optional.of(FARMER), false, 3, false, Optional.empty(), 0, List.of(), List.of(), List.of(),
                0, 0, 50, false, Optional.empty(), Optional.empty(), others, routine);
    }

    @Test
    void a_gesture_is_taken_after_the_temper_and_the_hour() {
        var gruff = of(Temper.GRUFF);
        var shy = of(Temper.SHY);
        var cheerful = of(Temper.CHEERFUL);
        assertThat(Gesture.JOKE.taken(gruff, at(0), Ties.NONE, Mood.CALM, 5).delta()).isNegative();
        assertThat(Gesture.JOKE.taken(cheerful, at(0), Ties.NONE, Mood.CALM, 5).delta()).isEqualTo(4);
        assertThat(Gesture.COMPLIMENT.taken(shy, at(0), Ties.NONE, Mood.CALM, 5).delta()).isEqualTo(4);
        var mourning = Gesture.JOKE.taken(cheerful, at(0), Ties.NONE, Mood.MOURNING, 5);
        assertThat(mourning.line().key()).startsWith("citymustgrow.act.joke.not_now.");
        assertThat(mourning.delta()).isNegative();
        assertThat(Gesture.TEASE.taken(cheerful, at(0), Ties.NONE, Mood.CALM, 5).line().key())
                .startsWith("citymustgrow.act.tease.stranger.");
        assertThat(Gesture.TEASE.taken(cheerful, at(60), Ties.NONE, Mood.CALM, 5).delta()).isPositive();
        assertThat(Gesture.COMFORT.taken(cheerful, at(0), Ties.NONE, Mood.CALM, 5).delta()).isZero();
        assertThat(Gesture.COMFORT.taken(cheerful, at(0), Ties.NONE, Mood.HUNGRY, 5).delta()).isEqualTo(5);
        assertThat(Gesture.COMPLIMENT.taken(cheerful, at(-30), Ties.NONE, Mood.CALM, 5).line().key()).startsWith("citymustgrow.act.wary.");
        assertThat(Gesture.COMPLIMENT.taken(cheerful, at(-80), Ties.NONE, Mood.CALM, 5).counted()).isFalse();
    }

    @Test
    void one_gesture_a_day_counts_and_gestures_alone_make_no_confidant() {
        var cheerful = of(Temper.CHEERFUL);
        var again = Gesture.JOKE.taken(cheerful, at(0), Ties.NONE.gestured(5), Mood.CALM, 5);
        assertThat(again.counted()).isFalse();
        assertThat(again.line().key()).isEqualTo("citymustgrow.act.again.cheerful");
        var acquaintances = new Acquaintances();
        for (long day = 0; day < 40; day++) {
            acquaintances.gesture(cheerful, PLAYER, 4, day);
        }
        assertThat(acquaintances.of(cheerful, PLAYER).value()).isEqualTo(Acquaintances.GESTURE_CAP);
        assertThat(acquaintances.ties(cheerful, PLAYER).gestureDay()).isEqualTo(39);
    }

    @Test
    void what_the_player_did_is_brought_up_once_the_next_days() {
        var person = of(Temper.WISE);
        var acquaintances = new Acquaintances();
        var planks = ResourceId.parse("minecraft:oak_planks");
        acquaintances.gift(person, PLAYER, Tastes.LOVED, 4, Optional.of(planks));
        var ties = acquaintances.ties(person, PLAYER);
        assertThat(ties.memory().orElseThrow().kind()).isEqualTo(Memory.Kind.LOVED_GIFT);
        var sameDay = Conversation.encounter(person, at(10), ties, Topic.NEWS, facts(Routine.FREE, List.of()), Optional.empty(), 4);
        assertThat(sameDay.recalled()).isFalse();
        var next = Conversation.encounter(person, at(10), ties, Topic.NEWS, facts(Routine.FREE, List.of()), Optional.empty(), 5);
        assertThat(next.recalled()).isTrue();
        assertThat(next.line().key()).startsWith("citymustgrow.talk.memory.loved_gift.");
        assertThat(next.line().args()).containsExactly(Line.Part.of(Line.Kind.ITEM, planks.toString()));
        acquaintances.recalled(person, PLAYER);
        var told = Conversation.encounter(person, at(10), acquaintances.ties(person, PLAYER), Topic.NEWS,
                facts(Routine.FREE, List.of()), Optional.empty(), 6);
        assertThat(told.recalled()).isFalse();
        var late = Conversation.encounter(person, at(10), ties, Topic.NEWS, facts(Routine.FREE, List.of()), Optional.empty(),
                4 + Memory.RECALL_DAYS + 1);
        assertThat(late.recalled()).isFalse();
    }

    @Test
    void a_blow_is_remembered_by_the_person_and_their_family() {
        var census = new Census(3);
        var person = census.arrive(0);
        var spouse = census.arrive(0);
        var stranger = census.arrive(0);
        census.marry(person.id(), spouse.id());
        var acquaintances = new Acquaintances();
        acquaintances.deed(census, person.id(), PLAYER, Deed.HURT, 3);
        assertThat(acquaintances.ties(person.id(), PLAYER).memory().orElseThrow().kind()).isEqualTo(Memory.Kind.HURT);
        assertThat(acquaintances.ties(spouse.id(), PLAYER).memory().orElseThrow().kind()).isEqualTo(Memory.Kind.KIN_HURT);
        assertThat(acquaintances.ties(stranger.id(), PLAYER).memory()).isEmpty();
    }

    @Test
    void a_friend_gives_a_keepsake_of_their_trade_now_and_then() {
        var person = of(Temper.CHEERFUL);
        var given = new TreeSet<Long>();
        for (long day = 0; day < 60; day++) {
            var encounter = Conversation.encounter(person, at(60), Ties.NONE, Topic.NEWS, facts(Routine.FREE, List.of()),
                    Optional.empty(), day);
            encounter.keepsake().ifPresent(keepsake -> {
                assertThat(keepsake.item()).isEqualTo(ResourceId.parse("minecraft:bread"));
                assertThat(encounter.line().key()).startsWith("citymustgrow.talk.keepsake.");
            });
            if (encounter.keepsake().isPresent()) {
                given.add(day);
            }
            var stranger = Conversation.encounter(person, at(0), Ties.NONE, Topic.NEWS, facts(Routine.FREE, List.of()),
                    Optional.empty(), day);
            assertThat(stranger.keepsake()).isEmpty();
        }
        assertThat(given).isNotEmpty();
        var gave = Ties.NONE.gave(10);
        for (long day = 10; day < 10 + Keepsakes.EVERY_DAYS; day++) {
            assertThat(Conversation.encounter(person, at(60), gave, Topic.NEWS, facts(Routine.FREE, List.of()), Optional.empty(), day)
                    .keepsake()).isEmpty();
        }
        assertThat(Keepsakes.of(Optional.empty(), true).item()).isEqualTo(ResourceId.parse("minecraft:dandelion"));
    }

    @Test
    void asleep_they_grumble_and_at_work_they_are_short_with_strangers() {
        var person = of(Temper.GRUFF);
        var asleep = Conversation.encounter(person, at(60), Ties.NONE, Topic.NEWS, facts(Routine.ASLEEP, List.of()), Optional.empty(), 3);
        assertThat(asleep.line().key()).startsWith("citymustgrow.talk.asleep.gruff.");
        var busy = new TreeSet<String>();
        for (long day = 0; day < 30; day++) {
            busy.add(Conversation.encounter(person, at(0), Ties.NONE, Topic.NEWS, facts(Routine.WORKING, List.of()), Optional.empty(), day)
                    .line().key().replaceAll("\\.\\d+$", ""));
            assertThat(Conversation.encounter(person, at(60), Ties.NONE, Topic.VILLAGE, facts(Routine.WORKING, List.of()),
                    Optional.empty(), day).line().key()).doesNotStartWith("citymustgrow.talk.busy.");
        }
        assertThat(busy).contains("citymustgrow.talk.busy.gruff", "citymustgrow.talk.news.none.gruff");
    }

    @Test
    void bonds_are_the_same_either_way_and_some_are_friends_and_some_rivals() {
        var counts = new EnumMap<Bond, Integer>(Bond.class);
        for (int i = 0; i < 2000; i++) {
            var a = new InhabitantId(new UUID(i, 7));
            var b = new InhabitantId(new UUID(i * 13L + 1, 3));
            assertThat(Bond.between(a, b)).isEqualTo(Bond.between(b, a));
            counts.merge(Bond.between(a, b), 1, Integer::sum);
        }
        assertThat(counts.get(Bond.FRIENDS)).isBetween(250, 470);
        assertThat(counts.get(Bond.RIVALS)).isBetween(120, 290);
        var someone = new InhabitantId(new UUID(4, 4));
        assertThat(Bond.between(someone, someone)).isEqualTo(Bond.NONE);
    }

    @Test
    void they_speak_of_their_family_first_and_of_anyone_else_now_and_then() {
        var person = of(Temper.WISE);
        var spouse = new Other(new InhabitantId(new UUID(9, 9)), "Rita", Ambient.Kin.SPOUSES);
        var keys = new TreeSet<String>();
        for (long day = 0; day < 40; day++) {
            var line = Conversation.answer(person, at(0), Topic.PEOPLE, facts(Routine.FREE, List.of(spouse)), Optional.empty(), day).line();
            assertThat(line.args()).containsExactly(Line.Part.text("Rita"));
            keys.add(line.key().replaceAll("\\.\\d+$", ""));
        }
        assertThat(keys).containsExactlyInAnyOrder("citymustgrow.talk.people.kin.spouses", "citymustgrow.talk.people.neutral");
        assertThat(Conversation.answer(person, at(0), Topic.PEOPLE, facts(Routine.FREE, List.of()), Optional.empty(), 1).line().key())
                .startsWith("citymustgrow.talk.people.none.");
        assertThat(Conversation.answer(person, at(-30), Topic.PEOPLE, facts(Routine.FREE, List.of(spouse)), Optional.empty(), 1)
                .line().key()).startsWith("citymustgrow.talk.curt.");
    }

    @Test
    void word_of_mouth_moves_those_who_hardly_know_the_player_once_a_day() {
        var person = of(Temper.CHATTY);
        var acquaintances = new Acquaintances();
        assertThat(acquaintances.hearsay(person, PLAYER, 1, 3)).isTrue();
        assertThat(acquaintances.hearsay(person, PLAYER, 1, 3)).isFalse();
        for (long day = 4; day < 40; day++) {
            acquaintances.hearsay(person, PLAYER, 1, day);
        }
        assertThat(acquaintances.of(person, PLAYER).value()).isEqualTo(Acquaintances.HEARSAY_CAP);
        var told = Ambient.exchange(new Ambient.Scene(new Ambient.Voice(person, "Ana", Optional.empty()),
                new Ambient.Voice(new InhabitantId(new UUID(8, 8)), "Rui", Optional.empty()), Ambient.Kin.NONE, Band.HOSTILE, "Steve",
                List.of(), Mood.CALM, Optional.empty(), Ambient.Time.DAY, 3, 0));
        assertThat(told.hearsay()).isIn(-1, 0);
        boolean spoken = false;
        for (long moment = 0; moment < 60 && !spoken; moment++) {
            var exchange = Ambient.exchange(new Ambient.Scene(new Ambient.Voice(person, "Ana", Optional.empty()),
                    new Ambient.Voice(new InhabitantId(new UUID(8, 8)), "Rui", Optional.empty()), Ambient.Kin.NONE, Band.HOSTILE, "Steve",
                    List.of(), Mood.CALM, Optional.empty(), Ambient.Time.DAY, 3, moment));
            spoken = exchange.lines().getFirst().key().startsWith("citymustgrow.gossip.player.bad.") && exchange.hearsay() == -1;
        }
        assertThat(spoken).isTrue();
    }
}
