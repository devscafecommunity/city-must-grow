package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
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

    /** A player married to one of a village's people, since a day; widowed if they died. */
    public record Marriage(VillageId village, InhabitantId spouse, long since, boolean widowed) {

        public Marriage {
            Objects.requireNonNull(village, "village");
            Objects.requireNonNull(spouse, "spouse");
        }
    }

    /** What came of a step: what was said, the courtship after (empty if none or ended), a relation change. */
    public record Step(Line line, Optional<Courtship> courtship, int delta, boolean refusedForGood, boolean wed) {

        public Step {
            Objects.requireNonNull(line, "line");
            Objects.requireNonNull(courtship, "courtship");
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
     * names of those of the family who are not), and the dowry brought ({@code dowry}).
     */
    public Step propose(Relation relation, List<String> against, boolean dowry, long day) {
        var random = Conversation.draw(person, day, 720);
        var temper = Temper.of(person);
        if (progress < RIPE) {
            return new Step(Conversation.pick(random, COURT + "propose.early." + temper.key(), 2), Optional.of(this), -1, false, false);
        }
        if (relation.band() != Band.CONFIDANT) {
            return new Step(Conversation.pick(random, COURT + "propose.unsure", 2), Optional.of(this), 0, false, false);
        }
        if (!against.isEmpty()) {
            return new Step(Conversation.pick(random, COURT + "propose.family", 2, Line.Part.text(String.join(" & ", against))),
                    Optional.of(this), 0, false, false);
        }
        if (!dowry) {
            return new Step(Conversation.pick(random, COURT + "propose.dowry", 2, Line.Part.number(DOWRY)), Optional.of(this), 0,
                    false, false);
        }
        return new Step(Conversation.pick(random, COURT + "propose.yes." + temper.key(), 2), Optional.empty(), 5, false, true);
    }
}
