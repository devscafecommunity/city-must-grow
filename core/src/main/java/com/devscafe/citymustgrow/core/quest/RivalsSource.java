package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Bad blood (decision missoes §3, «Rivais»): two people of the village who are rivals
 * ({@link Bond#RIVALS}); one asks the player to settle it. The player hears the other and asks a
 * witness, and learns the twist: one of the two lies, or a third stirs them both (then they are
 * confronted too). It ends siding with one, reconciling them, or exposing the one who stirred.
 * Siding with the liar is judged falsely; with the truthful, fairly.
 */
public final class RivalsSource implements QuestSource {

    public static final String ID = "rivals";
    public static final int DAYS = 5;
    static final String KEY = "citymustgrow.quest." + ID + ".";
    static final int SIDED = 15;
    static final int RECONCILED = 6;
    static final int EXPOSED_FRIENDS = 12;
    static final int EXPOSED = -20;

    /** Who is in the wrong. */
    enum Twist {
        GIVER_LIES, RIVAL_LIES, INSTIGATOR;

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final String RIVAL = "rival";
    static final String WITNESS = "witness";
    static final String INSTIGATOR = "instigator";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<QuestOffer> offers(QuestContext context, SimRandom random) {
        var people = context.people();
        var offers = new ArrayList<QuestOffer>();
        for (int i = 0; i < people.size(); i++) {
            for (int j = i + 1; j < people.size(); j++) {
                var a = people.get(i).id();
                var b = people.get(j).id();
                if (Bond.between(a, b) == Bond.RIVALS) {
                    offer(context, a, b, random.fork(a.value().getLeastSignificantBits() ^ b.value().getMostSignificantBits()))
                            .ifPresent(offers::add);
                }
            }
        }
        return offers;
    }

    private Optional<QuestOffer> offer(QuestContext context, InhabitantId a, InhabitantId b, SimRandom random) {
        var giver = random.chance(0.5) ? a : b;
        var rival = giver.equals(a) ? b : a;
        var twist = Twist.values()[random.nextInt(Twist.values().length)];
        Predicate<Inhabitant> other = person -> !person.id().equals(a) && !person.id().equals(b);
        // The witness is believed: a friend of the rival's, else anyone who is no friend of the giver's.
        var witness = first(context, other.and(person -> Bond.between(person.id(), rival) == Bond.FRIENDS))
                .or(() -> first(context, other.and(person -> Bond.between(person.id(), giver) != Bond.FRIENDS)));
        if (witness.isEmpty()) {
            return Optional.empty();
        }
        var roles = new LinkedHashMap<String, InhabitantId>();
        roles.put(QuestOffer.GIVER, giver);
        roles.put(RIVAL, rival);
        roles.put(WITNESS, witness.get());
        if (twist == Twist.INSTIGATOR) {
            // One who gains by the quarrel: a rival of either of them.
            var instigator = first(context, other.and(person -> !person.id().equals(witness.get()))
                    .and(person -> Bond.between(person.id(), giver) == Bond.RIVALS || Bond.between(person.id(), rival) == Bond.RIVALS));
            if (instigator.isEmpty()) {
                twist = Twist.RIVAL_LIES;
            } else {
                roles.put(INSTIGATOR, instigator.get());
            }
        }
        var low = a.value().compareTo(b.value()) < 0 ? a : b;
        var high = low.equals(a) ? b : a;
        return Optional.of(new QuestOffer(ID, context.village(), ID + ":" + low.value() + ":" + high.value(), roles, twist.key()));
    }

    private static Optional<InhabitantId> first(QuestContext context, Predicate<Inhabitant> which) {
        return context.people().stream().filter(which).map(Inhabitant::id).min(Comparator.comparing(InhabitantId::value));
    }

    @Override
    public QuestPlan plan(QuestOffer offer, Function<InhabitantId, String> names) {
        var twist = Twist.valueOf(offer.twist().toUpperCase(Locale.ROOT));
        var giver = Line.Part.text(names.apply(offer.giver()));
        var rival = Line.Part.text(names.apply(offer.roles().get(RIVAL)));
        var witness = Line.Part.text(names.apply(offer.roles().get(WITNESS)));
        var instigator = Line.Part.text(Optional.ofNullable(offer.roles().get(INSTIGATOR)).map(names).orElse(""));
        int variant = Math.floorMod(offer.origin().hashCode(), 2);
        var steps = new ArrayList<QuestPlan.Step>();
        steps.add(new QuestPlan.Step(RIVAL, Line.of(KEY + "hint.rival", rival),
                Line.of(KEY + "said.rival." + twist.key(), giver, instigator), true));
        steps.add(new QuestPlan.Step(WITNESS, Line.of(KEY + "hint.witness", witness, rival),
                Line.of(KEY + "said.witness." + twist.key(), giver, rival, instigator), true));
        var choices = new ArrayList<QuestPlan.Choice>();
        choices.add(new QuestPlan.Choice("side_giver", Line.of(KEY + "choice.side", giver),
                Line.of(KEY + "reply.side_giver." + twist.key(), rival), List.of(
                new Effect.Relation(QuestOffer.GIVER, SIDED), new Effect.Relation(RIVAL, -SIDED), judged(twist, Twist.GIVER_LIES),
                new Effect.Emeralds(2))));
        choices.add(new QuestPlan.Choice("side_rival", Line.of(KEY + "choice.side", rival),
                Line.of(KEY + "reply.side_rival", rival), List.of(
                new Effect.Relation(RIVAL, SIDED), new Effect.Relation(QuestOffer.GIVER, -SIDED), judged(twist, Twist.RIVAL_LIES))));
        choices.add(new QuestPlan.Choice("reconcile", Line.of(KEY + "choice.reconcile", giver, rival),
                Line.of(KEY + "reply.reconcile", rival), List.of(
                new Effect.Relation(QuestOffer.GIVER, RECONCILED), new Effect.Relation(RIVAL, RECONCILED),
                new Effect.Shown(Conduct.Event.RECONCILED), new Effect.Emeralds(1), new Effect.Settled())));
        if (twist == Twist.INSTIGATOR) {
            steps.add(new QuestPlan.Step(INSTIGATOR, Line.of(KEY + "hint.instigator", instigator),
                    Line.of(KEY + "said.instigator", giver, rival), true));
            choices.add(new QuestPlan.Choice("expose", Line.of(KEY + "choice.expose", instigator),
                    Line.of(KEY + "reply.expose", instigator, rival), List.of(
                    new Effect.Relation(QuestOffer.GIVER, EXPOSED_FRIENDS), new Effect.Relation(RIVAL, EXPOSED_FRIENDS),
                    new Effect.Relation(INSTIGATOR, EXPOSED), new Effect.Shown(Conduct.Event.JUDGED_FAIRLY), new Effect.Emeralds(3),
                    new Effect.Settled())));
        }
        return new QuestPlan(Line.of(KEY + "title", giver, rival), Line.of(KEY + "pitch." + variant, rival), steps, choices, DAYS);
    }

    /** Siding with whoever lies ({@code liar}) is judged falsely; with the other, fairly; taken in by a third, neither. */
    private static Effect judged(Twist twist, Twist liar) {
        if (twist == Twist.INSTIGATOR) {
            return new Effect.Shown(Conduct.Event.TAKEN_IN);
        }
        return new Effect.Shown(twist == liar ? Conduct.Event.JUDGED_FALSELY : Conduct.Event.JUDGED_FAIRLY);
    }
}
