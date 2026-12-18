package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A player courting one of a village's people, as Mount &amp; Blade courts: slow, and liable to fail
 * at every step (decision vida-social-e-gente-propria §3). Begun with a friend who is free and whose
 * temper does not frown on the player's conduct; a scene a day adds to it as the two suit each other;
 * the family must not stand against it; and the proposal asks a confidant, the courtship ripe and a
 * dowry for the village. No children with the player, no wedding in a click.
 *
 * <p>Not every marriage is a noble one ({@link Wedding.Kind}, decision §8): a humble family is
 * content with a shorter courtship and a feast at the bell instead of a dowry; a couple whose family
 * stands against it may run off ({@link #elope}); a family may offer a hand to a player of good name
 * without any courtship, and a widow or someone in want may take a brave player's protection
 * ({@link #offer}); a widowed player marries again more quietly.
 *
 * @param village  the village of the one courted
 * @param person   the one courted
 * @param progress 0 to {@link #RIPE}
 * @param lastScene the day of the last scene; −1 for none yet
 * @param since    the day it began
 */
public record Courtship(VillageId village, InhabitantId person, int progress, long lastScene, long since) {

    /** A courtship this far along may end in a proposal. */
    public static final int RIPE = 100;
    /** Refused, they will not hear of it for this many days. */
    public static final long CLOSED_DAYS = 30;
    /** What a temper that frowns on the player's conduct cannot get past. */
    public static final int FROWN = -20;
    /** Emeralds of the dowry, for the village's stock. */
    public static final int DOWRY = 8;
    /** What the family of the one married thinks the better of the player for it. */
    public static final int WEDDING_TO_FAMILY = 10;
    /** What the one courted or married thinks of a player courting someone else. */
    public static final int JEALOUSY = -20;
    /** A humble family is content with a courtship this far along. */
    public static final int VILLAGE_RIPE = 60;
    /** Loaves for the feast at the bell, a village wedding's gift to the family and the village. */
    public static final int FEAST = 6;
    /** Loaves for a widowed player's quieter wedding. */
    public static final int QUIET_FEAST = 3;
    /** The name (fame) a family wants of a player before it offers them a hand. */
    public static final int ARRANGED_FAME = 25;

    static final String COURT = "citymustgrow.court.";

    public Courtship {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(person, "person");
        progress = Math.clamp(progress, 0, RIPE);
    }

    /** Who the one courted is, as the courtship asks it. */
    public record Suitor(boolean adult, boolean serving, boolean married) {
    }

    /** What the player stands in now: courting someone, married to someone, or free. */
    public record Heart(Optional<Courtship> courting, Optional<Marriage> married) {

        public static final Heart FREE = new Heart(Optional.empty(), Optional.empty());

        public Heart {
            Objects.requireNonNull(courting, "courting");
            Objects.requireNonNull(married, "married");
        }

        public boolean free() {
            return courting.isEmpty() && married.isEmpty();
        }
    }

    /** A player married to one of a village's people, since a day; widowed if they died; and what kind of marriage. */
    public record Marriage(VillageId village, InhabitantId spouse, long since, boolean widowed, Wedding.Kind kind) {

        public Marriage {
            Objects.requireNonNull(village, "village");
            Objects.requireNonNull(spouse, "spouse");
            Objects.requireNonNull(kind, "kind");
        }

        /** A marriage made before there were kinds: the noble one, the only kind there was. */
        public Marriage(VillageId village, InhabitantId spouse, long since, boolean widowed) {
            this(village, spouse, since, widowed, Wedding.Kind.NOBLE);
        }
    }

    /**
     * What came of a step: what was said, the courtship after (empty if none or ended), a relation
     * change, and if they are wed, the kind of the marriage.
     */
    public record Step(Line line, Optional<Courtship> courtship, int delta, boolean refusedForGood, boolean wed, Wedding.Kind kind) {

        public Step {
            Objects.requireNonNull(line, "line");
            Objects.requireNonNull(courtship, "courtship");
            Objects.requireNonNull(kind, "kind");
        }

        public Step(Line line, Optional<Courtship> courtship, int delta, boolean refusedForGood, boolean wed) {
            this(line, courtship, delta, refusedForGood, wed, Wedding.Kind.NOBLE);
        }

        static Step wed(Line line, int delta, Wedding.Kind kind) {
            return new Step(line, Optional.empty(), delta, false, true, kind);
        }

        static Step said(Line line) {
            return new Step(line, Optional.empty(), 0, false, false);
        }
    }

    /**
     * {@code player} (bound so: {@code bond}) asks to court {@code person} of {@code village} on
     * {@code day}.
     */
    public static Step begin(VillageId village, InhabitantId person, Suitor suitor, Relation relation, Ties ties, Conduct conduct,
                             Heart bond, long day) {
        var random = Conversation.draw(person, day, 700);
        var temper = Temper.of(person);
        if (bond.married().filter(marriage -> !marriage.widowed()).isPresent()
                && !bond.married().get().spouse().equals(person)) {
            // Married, and courting another: they will have none of it, and it is talked of.
            return new Step(Conversation.pick(random, COURT + "begin.married", 2), Optional.empty(), JEALOUSY / 2, false, false);
        }
        if (bond.married().filter(marriage -> marriage.spouse().equals(person) && !marriage.widowed()).isPresent()) {
            return Step.said(Conversation.pick(random, COURT + "begin.already_wed", 2));
        }
        if (bond.courting().filter(court -> court.person().equals(person)).isPresent()) {
            return Step.said(Conversation.pick(random, COURT + "begin.already", 2));
        }
        if (bond.courting().isPresent()) {
            return Step.said(Conversation.pick(random, COURT + "begin.other", 2));
        }
        if (!suitor.adult()) {
            return Step.said(Conversation.pick(random, COURT + "begin.child", 2));
        }
        if (suitor.married()) {
            return new Step(Conversation.pick(random, COURT + "begin.taken", 2), Optional.empty(), -5, false, false);
        }
        if (suitor.serving()) {
            return Step.said(Conversation.pick(random, COURT + "begin.serving", 2));
        }
        if (ties.courtClosedUntil() > day) {
            return Step.said(Conversation.pick(random, COURT + "begin.closed", 2));
        }
        if (!relation.band().atLeast(Band.FRIEND)) {
            return Step.said(Conversation.pick(random, COURT + "begin.stranger." + temper.key(), 2));
        }
        if (conduct.regard(temper) <= FROWN) {
            return new Step(Conversation.pick(random, COURT + "begin.frown." + temper.key(), 2), Optional.empty(), -3, true, false);
        }
        return new Step(Conversation.pick(random, COURT + "begin.yes." + temper.key(), 2),
                Optional.of(new Courtship(village, person, 0, -1, day)), 2, false, false);
    }

    /** A scene of the courtship on {@code day}: one a day, and none while the village has its troubles. */
    public Step scene(Relation relation, Conduct conduct, Mood mood, long day) {
        var random = Conversation.draw(person, day, 710);
        var temper = Temper.of(person);
        if (lastScene == day) {
            return new Step(Conversation.pick(random, COURT + "scene.again", 2), Optional.of(this), 0, false, false);
        }
        if (mood.troubled()) {
            return new Step(Conversation.pick(random, COURT + "scene.troubled." + mood.key(), 2),
                    Optional.of(new Courtship(village, person, progress, day, since)), 0, false, false);
        }
        int gain = 8 + conduct.regard(temper) / 5 + random.nextInt(11) + Math.max(0, relation.value() - 40) / 10;
        if (gain <= 6) {
            return new Step(Conversation.pick(random, COURT + "scene.awkward." + temper.key(), 2),
                    Optional.of(new Courtship(village, person, progress, day, since)), -1, false, false);
        }
        var after = new Courtship(village, person, progress + gain, day, since);
        String how = after.progress >= RIPE ? "ripe" : "good." + temper.key();
        return new Step(Conversation.pick(random, COURT + "scene." + how, 2), Optional.of(after), 1, false, false);
    }

    /** What someone not courted says to a proposal. */
    public static Line notCourted(InhabitantId person, long day) {
        return Conversation.pick(Conversation.draw(person, day, 730), COURT + "propose.not_courted." + Temper.of(person).key(), 2);
    }

    /** A gift they loved warms it; something that hurt them cools it. */
    public Courtship moved(int by) {
        return new Courtship(village, person, progress + by, lastScene, since);
    }

    /**
     * The proposal on {@code day}: ripe, a confidant, the family not against it ({@code against}: the
     * names of those of the family who are not), and the dowry brought ({@code dowry}). The noble
     * marriage, as before there were other kinds.
     */
    public Step propose(Relation relation, List<String> against, boolean dowry, long day) {
        return propose(new Proposal(relation, against, false, false, false, false, dowry ? DOWRY : 0, 0, Conduct.UNKNOWN, false), day);
    }

    /**
     * What the player's offer meets: how the one asked stands with them, the family, and what the
     * player brings.
     *
     * @param relation       how the one asked stands with the player
     * @param against        the names of those of the family who stand against the player
     * @param humble         the family has no standing (no office among them): a village wedding will do
     * @param widowed        the one asked is widowed and has mourned
     * @param playerWidowed  the player is widowed: they marry again, quietly
     * @param hungry         the village rations its food: bread is worth more than love
     * @param emeralds       the emeralds the player carries
     * @param bread          the loaves the player carries
     * @param conduct        what the player has shown of themselves
     * @param familyFond     the family (or, with none, the village's elder) holds the player a friend
     */
    public record Proposal(Relation relation, List<String> against, boolean humble, boolean widowed, boolean playerWidowed,
                           boolean hungry, int emeralds, int bread, Conduct conduct, boolean familyFond) {

        public Proposal {
            Objects.requireNonNull(relation, "relation");
            against = List.copyOf(against);
            Objects.requireNonNull(conduct, "conduct");
        }
    }

    /**
     * What a marriage of a kind costs the player and does to the people around: emeralds (the dowry)
     * and bread (the feast) for the village's stock, what the family, the village and the spouse think
     * of the player after, and how fond of each other the two start ({@link Wedding#affection}).
     */
    public record Terms(int emeralds, int bread, int family, int village, int spouse, int affection) {
    }

    /** What family members of the one who ran off with the player think the worse of them for it. */
    public static final int ELOPED_TO_FAMILY = -30;

    /** The terms of a marriage of {@code kind} with the player; {@code hungry}: the village rations. */
    public static Terms terms(Wedding.Kind kind, boolean hungry) {
        return switch (kind) {
            case NOBLE -> new Terms(DOWRY, 0, WEDDING_TO_FAMILY, 0, 5, 60);
            case VILLAGE -> new Terms(0, FEAST, WEDDING_TO_FAMILY, 3, 5, 55);
            case ELOPEMENT -> new Terms(0, 0, ELOPED_TO_FAMILY, -2, 10, 70);
            case ARRANGED -> new Terms(0, 0, 15, 0, 0, 5);
            case CONVENIENCE -> new Terms(0, hungry ? FEAST : 0, 5, 0, 5, 0);
            case REMARRIAGE -> new Terms(0, QUIET_FEAST, WEDDING_TO_FAMILY, 0, 5, 45);
            case DISPENSATION -> new Terms(0, 0, 0, 0, 0, 30);
        };
    }

    /**
     * The proposal on {@code day} (decision §3 and §8): the courtship ripe for the family (a humble
     * one is content sooner), a confidant, the family not against it; then the kind: a widowed player
     * marries again quietly, a dowry makes it noble, a humble family takes a feast instead.
     */
    public Step propose(Proposal proposal, long day) {
        var random = Conversation.draw(person, day, 720);
        var temper = Temper.of(person);
        if (progress < (proposal.humble() ? VILLAGE_RIPE : RIPE)) {
            return new Step(Conversation.pick(random, COURT + "propose.early." + temper.key(), 2), Optional.of(this), -1, false, false);
        }
        if (proposal.relation().band() != Band.CONFIDANT) {
            return new Step(Conversation.pick(random, COURT + "propose.unsure", 2), Optional.of(this), 0, false, false);
        }
        if (!proposal.against().isEmpty()) {
            return new Step(Conversation.pick(random, COURT + "propose.family", 2, Line.Part.text(String.join(" & ", proposal.against()))),
                    Optional.of(this), 0, false, false);
        }
        Wedding.Kind kind;
        if (proposal.playerWidowed()) {
            kind = Wedding.Kind.REMARRIAGE;
        } else if (progress >= RIPE && proposal.emeralds() >= DOWRY || !proposal.humble()) {
            kind = Wedding.Kind.NOBLE;
        } else {
            kind = Wedding.Kind.VILLAGE;
        }
        var terms = terms(kind, proposal.hungry());
        if (proposal.emeralds() < terms.emeralds()) {
            return new Step(Conversation.pick(random, COURT + "propose.dowry", 2, Line.Part.number(DOWRY)), Optional.of(this), 0,
                    false, false);
        }
        if (proposal.bread() < terms.bread()) {
            return new Step(Conversation.pick(random, COURT + "propose.feast", 2, Line.Part.number(terms.bread())), Optional.of(this), 0,
                    false, false);
        }
        var line = kind == Wedding.Kind.NOBLE ? Conversation.pick(random, COURT + "propose.yes." + temper.key(), 2)
                : Conversation.pick(random, COURT + "wed." + kind.key(), 2);
        return Step.wed(line, terms.spouse(), kind);
    }

    /**
     * The player asks {@code person} ({@code suitor}), whom they do not court, on {@code day}, the
     * player's heart free ({@code heart}: courting nobody, married to nobody living): a widow or
     * someone of a hungry village takes a brave player's protection (convenience); a family fond of a
     * player of good name gives the hand (arranged); else nothing, as before.
     */
    public static Step offer(InhabitantId person, Suitor suitor, Heart heart, Proposal proposal, long day) {
        var random = Conversation.draw(person, day, 740);
        var band = proposal.relation().band();
        boolean free = heart.courting().isEmpty() && heart.married().filter(marriage -> !marriage.widowed()).isEmpty();
        if (!free || !suitor.adult() || suitor.married() || suitor.serving()) {
            return Step.said(notCourted(person, day));
        }
        if ((proposal.widowed() || proposal.hungry()) && proposal.conduct().valor() >= Conduct.TRAIT_AT && band.atLeast(Band.FRIENDLY)
                && proposal.against().isEmpty()) {
            var terms = terms(Wedding.Kind.CONVENIENCE, proposal.hungry());
            if (proposal.bread() < terms.bread()) {
                return Step.said(Conversation.pick(random, COURT + "propose.feast", 2, Line.Part.number(terms.bread())));
            }
            return Step.wed(Conversation.pick(random, COURT + "wed.convenience", 2), terms.spouse(), Wedding.Kind.CONVENIENCE);
        }
        if (proposal.familyFond() && proposal.conduct().fame() >= ARRANGED_FAME && band.atLeast(Band.NEUTRAL)
                && proposal.against().isEmpty()) {
            return Step.wed(Conversation.pick(random, COURT + "wed.arranged", 2), terms(Wedding.Kind.ARRANGED, false).spouse(),
                    Wedding.Kind.ARRANGED);
        }
        return Step.said(notCourted(person, day));
    }

    /**
     * The two run off together on {@code day}: the courtship ripe as for a humble family, a confidant,
     * and a family that stands against it (else there is no need: they should ask properly). The
     * family will not forgive it soon.
     */
    public Step elope(Proposal proposal, long day) {
        var random = Conversation.draw(person, day, 750);
        var temper = Temper.of(person);
        if (progress < VILLAGE_RIPE) {
            return new Step(Conversation.pick(random, COURT + "propose.early." + temper.key(), 2), Optional.of(this), -1, false, false);
        }
        if (proposal.relation().band() != Band.CONFIDANT) {
            return new Step(Conversation.pick(random, COURT + "propose.unsure", 2), Optional.of(this), 0, false, false);
        }
        if (proposal.against().isEmpty()) {
            return new Step(Conversation.pick(random, COURT + "elope.no_need", 2), Optional.of(this), 0, false, false);
        }
        return Step.wed(Conversation.pick(random, COURT + "wed.elopement", 2, Line.Part.text(String.join(" & ", proposal.against()))),
                terms(Wedding.Kind.ELOPEMENT, false).spouse(), Wedding.Kind.ELOPEMENT);
    }
}
