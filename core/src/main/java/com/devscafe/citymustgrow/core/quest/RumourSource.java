package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.social.Temper;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Talk behind someone's back (decision missoes §3, «Boato»): someone of the village spreads talk
 * about the giver. The suspects are who would: the giver's rivals and the village's chatty ones.
 * Each says where they were and who can vouch for it; the one who did it lies, and only their voucher
 * gives them away. The player may accuse one of them, or let it go: the right one is judged fairly,
 * an innocent one wrongly.
 */
public final class RumourSource implements QuestSource {

    public static final String ID = "rumour";
    public static final int DAYS = 4;
    public static final int MOST_SUSPECTS = 3;
    static final String KEY = "citymustgrow.quest." + ID + ".";
    static final String SUSPECT = "suspect";
    static final String VOUCHER = "voucher";
    static final String CULPRIT = "culprit";
    static final int CAUGHT = 15;
    static final int SHAMED = -10;
    static final int WRONGED = -20;
    static final int DISAPPOINTED = -5;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public List<QuestOffer> offers(QuestContext context, SimRandom random) {
        var offers = new ArrayList<QuestOffer>();
        for (var giver : context.people()) {
            offer(context, giver.id(), random.fork(giver.id().value().getLeastSignificantBits())).ifPresent(offers::add);
        }
        return offers;
    }

    private Optional<QuestOffer> offer(QuestContext context, InhabitantId giver, SimRandom random) {
        var byId = Comparator.comparing((Inhabitant person) -> person.id().value());
        var others = context.people().stream().filter(person -> !person.id().equals(giver)).sorted(byId).toList();
        var suspects = new LinkedHashSet<InhabitantId>();
        others.stream().filter(person -> Bond.between(person.id(), giver) == Bond.RIVALS).forEach(person -> suspects.add(person.id()));
        others.stream().filter(person -> Temper.of(person.id()) == Temper.CHATTY && Bond.between(person.id(), giver) != Bond.FRIENDS)
                .forEach(person -> suspects.add(person.id()));
        var named = suspects.stream().limit(MOST_SUSPECTS).toList();
        if (named.size() < 2) {
            return Optional.empty();
        }
        var vouchers = new ArrayList<InhabitantId>();
        for (var suspect : named) {
            var free = others.stream().map(Inhabitant::id)
                    .filter(person -> !named.contains(person) && !vouchers.contains(person)).toList();
            var voucher = free.stream().filter(person -> Bond.between(person, suspect) == Bond.FRIENDS).findFirst()
                    .or(() -> free.stream().findFirst());
            if (voucher.isEmpty()) {
                return Optional.empty();
            }
            vouchers.add(voucher.get());
        }
        int culprit = random.nextInt(named.size());
        var roles = new LinkedHashMap<String, InhabitantId>();
        roles.put(QuestOffer.GIVER, giver);
        for (int i = 0; i < named.size(); i++) {
            roles.put(SUSPECT + i, named.get(i));
            roles.put(VOUCHER + i, vouchers.get(i));
        }
        roles.put(CULPRIT, named.get(culprit));
        return Optional.of(new QuestOffer(ID, context.village(), ID + ":" + giver.value(), roles, Integer.toString(culprit)));
    }

    @Override
    public QuestPlan plan(QuestOffer offer, Function<InhabitantId, String> names) {
        int culprit = Integer.parseInt(offer.twist());
        var giver = Line.Part.text(names.apply(offer.giver()));
        int variant = Math.floorMod(offer.origin().hashCode(), 2);
        var steps = new ArrayList<QuestPlan.Step>();
        var choices = new ArrayList<QuestPlan.Choice>();
        for (int i = 0; offer.roles().containsKey(SUSPECT + i); i++) {
            var suspect = Line.Part.text(names.apply(offer.roles().get(SUSPECT + i)));
            var voucher = Line.Part.text(names.apply(offer.roles().get(VOUCHER + i)));
            steps.add(new QuestPlan.Step(SUSPECT + i, Line.of(KEY + "hint.suspect", suspect),
                    Line.of(KEY + "said.suspect." + Math.floorMod(i + variant, 2), voucher, giver), true));
            steps.add(new QuestPlan.Step(VOUCHER + i, Line.of(KEY + "hint.voucher", voucher, suspect),
                    Line.of(KEY + "said.voucher." + (i == culprit ? "false" : "true"), suspect), false));
            choices.add(new QuestPlan.Choice("accuse_" + i, Line.of(KEY + "choice.accuse", suspect),
                    Line.of(KEY + "reply.accuse." + (i == culprit ? "right" : "wrong"), suspect), i == culprit
                    ? List.of(new Effect.Relation(QuestOffer.GIVER, CAUGHT), new Effect.Relation(SUSPECT + i, SHAMED),
                            new Effect.Shown(Conduct.Event.JUDGED_FAIRLY), new Effect.Emeralds(2))
                    : List.of(new Effect.Relation(SUSPECT + i, WRONGED), new Effect.Relation(QuestOffer.GIVER, DISAPPOINTED),
                            new Effect.Shown(Conduct.Event.ACCUSED_WRONGLY))));
        }
        choices.add(new QuestPlan.Choice("let_go", Line.of(KEY + "choice.let_go"), Line.of(KEY + "reply.let_go"), List.of(
                new Effect.Relation(QuestOffer.GIVER, DISAPPOINTED), new Effect.Shown(Conduct.Event.SPARED))));
        return new QuestPlan(Line.of(KEY + "title", giver), Line.of(KEY + "pitch." + variant), steps, choices, DAYS);
    }
}
