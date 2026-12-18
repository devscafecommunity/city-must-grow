package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Conduct, witnesses, pressing and courting (decision vida-social-e-gente-propria). */
class CourtshipAndConductTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final VillageId VILLAGE = new VillageId(new UUID(3, 3));

    private static InhabitantId of(Temper temper) {
        for (long i = 0; ; i++) {
            var id = new InhabitantId(new UUID(i, i * 31));
            if (Temper.of(id) == temper) {
                return id;
            }
        }
    }

    private static Relation at(int value) {
        return new Relation(value, 3, -1, 0);
    }

    @Test
    void conduct_is_weighed_by_each_temper_and_meets_strangers() {
        var brave = Conduct.UNKNOWN;
        for (int i = 0; i < 80; i++) {
            brave = brave.after(Conduct.Event.HOSTILE_KILLED);
        }
        assertThat(brave.valor()).isEqualTo(80);
        assertThat(brave.regard(Temper.GRUFF)).isGreaterThan(brave.regard(Temper.SHY));
        assertThat(brave.traits()).containsExactly(Conduct.Trait.BRAVE);
        var cruel = Conduct.UNKNOWN.after(Conduct.Event.KILLED).after(Conduct.Event.KILLED).after(Conduct.Event.KILLED);
        assertThat(cruel.traits()).containsExactly(Conduct.Trait.CRUEL);
        assertThat(cruel.firstImpression(Temper.SHY)).isNegative();

        var acquaintances = new Acquaintances();
        var person = of(Temper.SHY);
        assertThat(acquaintances.talk(person, PLAYER, 1, -5).value()).isEqualTo(-4);
        // The first impression is made once.
        assertThat(acquaintances.talk(person, PLAYER, 2, -5).value()).isEqualTo(-3);
    }

    @Test
    void only_witnesses_know_at_once_the_rest_hear_the_next_day_and_an_unseen_killing_is_never_known() {
        var census = new Census(3);
        var victim = census.arrive(0);
        var spouse = census.arrive(0);
        var witness = census.arrive(0);
        var bystander = census.arrive(0);
        census.marry(victim.id(), spouse.id());
        var acquaintances = new Acquaintances();
        assertThat(acquaintances.deed(census, victim.id(), PLAYER, Deed.HURT, 4, Set.of(witness.id()))).isTrue();
        assertThat(acquaintances.of(victim.id(), PLAYER).value()).isEqualTo(Deed.HURT.toPerson());
        assertThat(acquaintances.of(witness.id(), PLAYER).value()).isEqualTo(Acquaintances.WITNESSED_HURT);
        assertThat(acquaintances.of(spouse.id(), PLAYER).value()).isZero();
        acquaintances.spread(census, 4);
        assertThat(acquaintances.of(spouse.id(), PLAYER).value()).isZero();
        acquaintances.spread(census, 5);
        assertThat(acquaintances.of(spouse.id(), PLAYER).value()).isEqualTo(Deed.HURT.toKin() / 2);
        assertThat(acquaintances.ties(spouse.id(), PLAYER).memory().orElseThrow().kind()).isEqualTo(Memory.Kind.KIN_HURT);
        assertThat(acquaintances.of(bystander.id(), PLAYER).value()).isZero();
        assertThat(acquaintances.words()).isEmpty();

        var unseen = new Acquaintances();
        assertThat(unseen.deed(census, victim.id(), PLAYER, Deed.KILLED, 6, Set.of())).isFalse();
        unseen.spread(census, 9);
        assertThat(unseen.of(spouse.id(), PLAYER).value()).isZero();
    }

    @Test
    void pressing_works_only_on_a_refusal_of_the_day_once_and_armour_makes_threats_work() {
        var shy = of(Temper.SHY);
        var refusing = Ties.NONE.refusing(Conversation.Topic.RUMOURS, 5);
        assertThat(Speech.press(Speech.Approach.PERSUADE, shy, at(0), Ties.NONE, Conduct.UNKNOWN, Speech.Appearance.PLAIN, 5)
                .line().key()).startsWith("citymustgrow.speech.nothing.");
        assertThat(Speech.press(Speech.Approach.PERSUADE, shy, at(0), refusing.pressed(5), Conduct.UNKNOWN, Speech.Appearance.PLAIN, 5)
                .line().key()).startsWith("citymustgrow.speech.again.");
        double plain = Speech.chance(Speech.Approach.INTIMIDATE, shy, at(0), Conduct.UNKNOWN, Speech.Appearance.PLAIN);
        double armoured = Speech.chance(Speech.Approach.INTIMIDATE, shy, at(0), Conduct.UNKNOWN, new Speech.Appearance(20, false));
        assertThat(armoured).isGreaterThan(plain + 0.4);
        var gruff = of(Temper.GRUFF);
        assertThat(Speech.chance(Speech.Approach.INTIMIDATE, gruff, at(0), Conduct.UNKNOWN, Speech.Appearance.PLAIN))
                .isLessThan(plain);
        int yielded = 0;
        int intimidatedCost = 0;
        for (long day = 0; day < 200; day++) {
            var outcome = Speech.press(Speech.Approach.INTIMIDATE, shy, at(0), Ties.NONE.refusing(Conversation.Topic.RUMOURS, day),
                    Conduct.UNKNOWN, new Speech.Appearance(20, false), day);
            if (outcome.success()) {
                yielded++;
                intimidatedCost = outcome.delta();
            }
        }
        assertThat(yielded).isBetween(150, 200);
        assertThat(intimidatedCost).isNegative();
    }

    @Test
    void a_friend_may_be_courted_a_scene_a_day_and_won_with_family_and_dowry() {
        var wise = of(Temper.WISE);
        var free = new Courtship.Suitor(true, false, false);
        assertThat(Courtship.begin(VILLAGE, wise, free, at(10), Ties.NONE, Conduct.UNKNOWN, Courtship.Heart.FREE, 1).courtship()).isEmpty();
        var liar = new Conduct(0, -90, 0, 0);
        var frowned = Courtship.begin(VILLAGE, wise, free, at(60), Ties.NONE, liar, Courtship.Heart.FREE, 1);
        assertThat(frowned.refusedForGood()).isTrue();
        assertThat(Courtship.begin(VILLAGE, wise, new Courtship.Suitor(true, false, true), at(60), Ties.NONE, Conduct.UNKNOWN,
                Courtship.Heart.FREE, 1).line().key()).startsWith("citymustgrow.court.begin.taken.");
        var honest = new Conduct(0, 80, 40, 0);
        var begun = Courtship.begin(VILLAGE, wise, free, at(60), Ties.NONE, honest, Courtship.Heart.FREE, 1);
        var court = begun.courtship().orElseThrow();
        assertThat(court.scene(at(60), honest, Mood.CALM, 2).courtship().orElseThrow().progress()).isPositive();
        var same = court.scene(at(60), honest, Mood.CALM, 2).courtship().orElseThrow().scene(at(60), honest, Mood.CALM, 2);
        assertThat(same.line().key()).startsWith("citymustgrow.court.scene.again.");
        assertThat(court.scene(at(60), honest, Mood.MOURNING, 3).courtship().orElseThrow().progress()).isZero();
        long day = 2;
        while (court.progress() < Courtship.RIPE && day < 60) {
            court = court.scene(at(60), honest, Mood.CALM, day++).courtship().orElseThrow();
        }
        assertThat(court.progress()).isEqualTo(Courtship.RIPE);
        assertThat(day).isLessThan(20);
        assertThat(court.propose(at(60), List.of(), true, day).line().key()).startsWith("citymustgrow.court.propose.unsure.");
        assertThat(court.propose(at(90), List.of("Rui"), true, day).line().args()).containsExactly(Line.Part.text("Rui"));
        assertThat(court.propose(at(90), List.of(), false, day).line().key()).startsWith("citymustgrow.court.propose.dowry.");
        assertThat(court.propose(at(90), List.of(), true, day).wed()).isTrue();

        var married = new Courtship.Heart(Optional.empty(), Optional.of(new Courtship.Marriage(VILLAGE, wise, day, false)));
        var another = Courtship.begin(VILLAGE, of(Temper.CHEERFUL), free, at(60), Ties.NONE, honest, married, day);
        assertThat(another.courtship()).isEmpty();
        assertThat(another.line().key()).startsWith("citymustgrow.court.begin.married.");
    }

    @Test
    void someone_wed_to_a_player_is_no_longer_single_for_the_village() {
        var census = new Census(3);
        var bride = census.arrive(0);
        census.wedOutsider(bride.id(), new InhabitantId(PLAYER));
        assertThat(census.find(bride.id()).orElseThrow().spouse()).contains(new InhabitantId(PLAYER));
    }
}
