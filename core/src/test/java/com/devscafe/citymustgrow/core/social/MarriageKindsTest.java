package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.Wedding;
import com.devscafe.citymustgrow.core.village.Wedding.Kind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The player reaches the other kinds of marriage too (decision vida-social-e-gente-propria §8), and
 * the village's people talk of every marriage: as news, of others, of their own, overheard.
 */
class MarriageKindsTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(1, 1));
    private static final InhabitantId PERSON = new InhabitantId(new UUID(5, 6));
    private static final long DAY = 40;
    private static final Conduct BRAVE = new Conduct(30, 30, 30, 40);

    private static Relation at(int value) {
        return new Relation(value, -1, -1, 0);
    }

    private static Courtship.Proposal proposal(int relation, List<String> against, boolean humble, boolean playerWidowed, int emeralds,
                                               int bread) {
        return new Courtship.Proposal(at(relation), against, humble, false, playerWidowed, false, emeralds, bread, Conduct.UNKNOWN, false);
    }

    private static Courtship court(int progress) {
        return new Courtship(VILLAGE, PERSON, progress, -1, 0);
    }

    @Test
    void a_humble_family_takes_a_shorter_courtship_and_a_feast_instead_of_a_dowry() {
        assertThat(court(Courtship.VILLAGE_RIPE - 1).propose(proposal(90, List.of(), true, false, 0, 9), DAY).line().key())
                .startsWith("citymustgrow.court.propose.early.");
        var noBread = court(Courtship.VILLAGE_RIPE).propose(proposal(90, List.of(), true, false, 0, 0), DAY);
        assertThat(noBread.wed()).isFalse();
        assertThat(noBread.line().key()).startsWith("citymustgrow.court.propose.feast.");
        assertThat(noBread.line().args()).containsExactly(Line.Part.number(Courtship.FEAST));

        var feast = court(Courtship.VILLAGE_RIPE).propose(proposal(90, List.of(), true, false, 0, Courtship.FEAST), DAY);

        assertThat(feast.wed()).isTrue();
        assertThat(feast.kind()).isEqualTo(Kind.VILLAGE);
        assertThat(feast.line().key()).startsWith("citymustgrow.court.wed.village.");
        assertThat(Courtship.terms(Kind.VILLAGE, false).bread()).isEqualTo(Courtship.FEAST);
        assertThat(Courtship.terms(Kind.VILLAGE, false).emeralds()).isZero();
    }

    @Test
    void a_family_of_standing_wants_the_long_courtship_and_the_dowry() {
        assertThat(court(Courtship.VILLAGE_RIPE).propose(proposal(90, List.of(), false, false, 20, 20), DAY).line().key())
                .startsWith("citymustgrow.court.propose.early.");
        assertThat(court(Courtship.RIPE).propose(proposal(90, List.of(), false, false, 0, 20), DAY).line().key())
                .startsWith("citymustgrow.court.propose.dowry.");
        var noble = court(Courtship.RIPE).propose(proposal(90, List.of(), false, false, Courtship.DOWRY, 0), DAY);
        assertThat(noble.kind()).isEqualTo(Kind.NOBLE);
        assertThat(noble.line().key()).startsWith("citymustgrow.court.propose.yes.");
        // A humble family takes a dowry too, once the courtship is fully ripe.
        assertThat(court(Courtship.RIPE).propose(proposal(90, List.of(), true, false, Courtship.DOWRY, 0), DAY).kind())
                .isEqualTo(Kind.NOBLE);
    }

    @Test
    void a_widowed_player_marries_again_quietly() {
        var again = court(Courtship.RIPE).propose(proposal(90, List.of(), false, true, 0, Courtship.QUIET_FEAST), DAY);

        assertThat(again.wed()).isTrue();
        assertThat(again.kind()).isEqualTo(Kind.REMARRIAGE);
        assertThat(again.line().key()).startsWith("citymustgrow.court.wed.remarriage.");
    }

    @Test
    void lovers_run_off_only_against_the_familys_will_and_the_family_resents_it() {
        assertThat(court(Courtship.VILLAGE_RIPE).elope(proposal(90, List.of(), false, false, 0, 0), DAY).line().key())
                .startsWith("citymustgrow.court.elope.no_need.");
        assertThat(court(Courtship.VILLAGE_RIPE).elope(proposal(50, List.of("Rui"), false, false, 0, 0), DAY).line().key())
                .startsWith("citymustgrow.court.propose.unsure.");
        assertThat(court(10).elope(proposal(90, List.of("Rui"), false, false, 0, 0), DAY).wed()).isFalse();
        // The family against stops a proposal, never a flight.
        assertThat(court(Courtship.RIPE).propose(proposal(90, List.of("Rui"), false, false, 99, 99), DAY).wed()).isFalse();

        var flight = court(Courtship.VILLAGE_RIPE).elope(proposal(90, List.of("Rui"), false, false, 0, 0), DAY);

        assertThat(flight.wed()).isTrue();
        assertThat(flight.kind()).isEqualTo(Kind.ELOPEMENT);
        assertThat(flight.line().args()).containsExactly(Line.Part.text("Rui"));
        assertThat(Courtship.terms(Kind.ELOPEMENT, false).family()).isEqualTo(Courtship.ELOPED_TO_FAMILY).isNegative();
        assertThat(Conduct.UNKNOWN.after(Conduct.Event.ELOPED).honesty()).isNegative();
    }

    @Test
    void without_courting_a_family_offers_a_hand_and_a_widow_takes_protection() {
        var free = new Courtship.Suitor(true, false, false);
        var famous = new Conduct(40, 40, 40, 0);
        var arranged = Courtship.offer(PERSON, free, Courtship.Heart.FREE,
                new Courtship.Proposal(at(0), List.of(), false, false, false, false, 0, 0, famous, true), DAY);
        assertThat(arranged.kind()).isEqualTo(Kind.ARRANGED);
        assertThat(arranged.wed()).isTrue();
        // Not fond enough of the player, or the player of no name: as before, they are not courted.
        assertThat(Courtship.offer(PERSON, free, Courtship.Heart.FREE,
                new Courtship.Proposal(at(0), List.of(), false, false, false, false, 0, 0, famous, false), DAY).line().key())
                .startsWith("citymustgrow.court.propose.not_courted.");
        assertThat(Courtship.offer(PERSON, free, Courtship.Heart.FREE,
                new Courtship.Proposal(at(0), List.of(), false, false, false, false, 0, 0, Conduct.UNKNOWN, true), DAY).wed()).isFalse();

        var widow = Courtship.offer(PERSON, free, Courtship.Heart.FREE,
                new Courtship.Proposal(at(20), List.of(), false, true, false, false, 0, 0, BRAVE, false), DAY);
        assertThat(widow.kind()).isEqualTo(Kind.CONVENIENCE);
        assertThat(widow.line().key()).startsWith("citymustgrow.court.wed.convenience.");
        // A hungry village wants bread for it.
        assertThat(Courtship.offer(PERSON, free, Courtship.Heart.FREE,
                new Courtship.Proposal(at(20), List.of(), false, false, false, true, 0, 0, BRAVE, false), DAY).line().key())
                .startsWith("citymustgrow.court.propose.feast.");
        // Married, courting someone, or offered to a child: nothing.
        var married = new Courtship.Heart(Optional.empty(), Optional.of(new Courtship.Marriage(VILLAGE, new InhabitantId(new UUID(7, 7)),
                0, false)));
        assertThat(Courtship.offer(PERSON, free, married,
                new Courtship.Proposal(at(20), List.of(), false, true, false, false, 0, 0, BRAVE, false), DAY).wed()).isFalse();
        assertThat(Courtship.offer(PERSON, new Courtship.Suitor(false, false, false), Courtship.Heart.FREE,
                new Courtship.Proposal(at(20), List.of(), false, true, false, false, 0, 0, BRAVE, false), DAY).wed()).isFalse();
    }

    @Test
    void a_marriage_made_before_there_were_kinds_is_noble() {
        assertThat(new Courtship.Marriage(VILLAGE, PERSON, 0, false).kind()).isEqualTo(Kind.NOBLE);
        assertThat(new Courtship.Step(Line.of("x"), Optional.empty(), 0, false, true).kind()).isEqualTo(Kind.NOBLE);
    }

    private static Conversation.Facts facts(Wedding.Told told) {
        return new Conversation.Facts("Ribeira", Optional.empty(), false, 1, false, Optional.of("Rui"), 0, List.of(),
                List.<Chronicle.Entry>of(), List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty(), List.of(),
                Conversation.Routine.FREE, List.of(told), Optional.of(told));
    }

    @Test
    void the_village_tells_who_married_whom_and_how() {
        var eloped = new Wedding.Told("Ana", "Rui", Kind.ELOPEMENT, Optional.empty(), true, false);
        var cold = new Wedding.Told("Eva", "Tó", Kind.CONVENIENCE, Optional.of(Wedding.Tale.COLD), false, false);
        boolean news = false;
        boolean tale = false;
        boolean own = false;
        for (long day = 0; day < 40; day++) {
            var said = Conversation.answer(PERSON, at(50), Conversation.Topic.NEWS, facts(eloped), Optional.empty(), day).line();
            if (said.key().startsWith("citymustgrow.talk.wedding.elopement.")) {
                news = true;
                assertThat(said.args()).containsExactly(Line.Part.text("Ana"), Line.Part.text("Rui"));
            }
            tale |= Conversation.answer(PERSON, at(50), Conversation.Topic.PEOPLE, facts(cold), Optional.empty(), day).line().key()
                    .startsWith("citymustgrow.talk.tale.cold.");
            own |= Conversation.answer(PERSON, at(50), Conversation.Topic.FAMILY, facts(cold), Optional.empty(), day).line().key()
                    .startsWith("citymustgrow.talk.family.tale.cold.");
        }
        assertThat(news).as("a recent elopement is news").isTrue();
        assertThat(tale).as("a cold marriage is a tale told of others").isTrue();
        assertThat(own).as("and one's own").isTrue();
    }

    @Test
    void two_overheard_talk_of_a_wedding_with_the_couples_names() {
        var told = new Wedding.Told("Ana", "Rui", Kind.ARRANGED, Optional.empty(), true, false);
        boolean heard = false;
        for (long moment = 0; moment < 60 && !heard; moment++) {
            var scene = new Ambient.Scene(new Ambient.Voice(PERSON, "Eva", Optional.empty()),
                    new Ambient.Voice(new InhabitantId(new UUID(8, 8)), "Tó", Optional.empty()), Ambient.Kin.NONE, Band.NEUTRAL, "Steve",
                    List.of(), Mood.CALM, Optional.empty(), Ambient.Time.DAY, DAY, moment, Optional.empty(), Optional.of(told));
            var talk = Ambient.exchange(scene);
            if (talk.lines().getFirst().key().startsWith("citymustgrow.gossip.wedding.arranged.")) {
                heard = true;
                assertThat(talk.lines().getFirst().args()).contains(Line.Part.text("Ana"), Line.Part.text("Rui"));
                assertThat(talk.lines().getLast().key()).endsWith(".b");
            }
        }
        assertThat(heard).isTrue();
    }
}
