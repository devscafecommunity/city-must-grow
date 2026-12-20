package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * The missions of one kind of {@link Errand} (decision missoes §11): the village's problem of that
 * kind, asked by one of its people (one of those the errand falls to, else anyone grown), drawn from
 * the village's stream. Its plan is one step, the deed out there, needed to settle it; each ending
 * also goes in the village's chronicle ({@code quest_<id>}). Words: {@code citymustgrow.quest.<id>.}
 * {@code title} (the giver), {@code pitch.<n>}, {@code hint} and {@code said} (the errand's words; a
 * counted hint ends with how many are done, and of how many), {@code choice.<key>}, {@code reply.<key>}.
 */
public final class ErrandSource implements QuestSource {

    /** Ways of saying each errand's pitch. */
    public static final int PITCHES = 2;
    /** The chronicle's key of a settled errand: {@code quest_<id>}. */
    public static final String CHRONICLE = "quest_";

    private final Errand errand;
    private final String key;

    public ErrandSource(Errand errand) {
        this.errand = Objects.requireNonNull(errand, "errand");
        this.key = "citymustgrow.quest." + errand.id() + ".";
    }

    public Errand errand() {
        return errand;
    }

    @Override
    public String id() {
        return errand.id();
    }

    @Override
    public List<QuestOffer> offers(QuestContext context, SimRandom random) {
        if (context.people().isEmpty()) {
            return List.of();
        }
        return errand.draft(context, random.fork(1)).map(draft -> {
            var askers = context.people().stream().filter(errand.asks()).toList();
            var pool = askers.isEmpty() ? context.people() : askers;
            var giver = pool.get(random.fork(2).nextInt(pool.size())).id();
            return List.of(new QuestOffer(id(), context.village(), id() + ":" + draft.key(), Map.of(QuestOffer.GIVER, giver),
                    draft.twist(), draft.places()));
        }).orElse(List.of());
    }

    @Override
    public QuestPlan plan(QuestOffer offer, Function<InhabitantId, String> names) {
        var giver = Line.Part.text(names.apply(offer.giver()));
        var words = new ArrayList<Line.Part>();
        words.add(giver);
        words.addAll(errand.words(offer));
        var objective = errand.objective(offer);
        var hint = new ArrayList<>(words);
        if (objective.needed() > 1) {
            hint.add(Line.Part.number(objective.needed()));
            hint.add(Line.Part.number(0));
        }
        var step = new QuestPlan.Step(objective.goesTo().orElse(QuestOffer.GIVER), new Line(key + "hint", "", hint),
                new Line(key + "said", "", words), true, objective);
        var chronicled = new Effect.Chronicled(CHRONICLE + id());
        var choices = errand.endings(offer).stream().map(ending -> {
            var effects = new ArrayList<>(ending.effects());
            effects.add(chronicled);
            return new QuestPlan.Choice(ending.key(), Line.of(key + "choice." + ending.key()), new Line(key + "reply." + ending.key(), "",
                    words), effects);
        }).toList();
        int pitch = Math.floorMod(offer.origin().hashCode(), PITCHES);
        return new QuestPlan(Line.of(key + "title", giver), new Line(key + "pitch." + pitch, "", words), List.of(step), choices,
                errand.days(offer), errand.given(offer));
    }

    /** Whether {@code person} is one the errand falls to. */
    boolean asks(Inhabitant person) {
        return errand.asks().test(person);
    }
}
