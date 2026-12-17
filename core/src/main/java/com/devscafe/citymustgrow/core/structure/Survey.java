package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Many recipes drawn and counted: how many give a structure and why the others do not, how each
 * measure spreads (with the recipes at both ends, to go and look at), which refinements are broken
 * and by which recipes, and how many of the structures differ. What a change to a generator is
 * judged by before anyone walks into a house.
 */
public record Survey(int asked, int built, int different, NavigableMap<String, Integer> inviable,
                     NavigableMap<String, Spread> measures, List<Broken> broken) {

    /** This many recipes are named for a broken refinement. */
    public static final int EXAMPLES = 5;

    /** How a measure spreads over the structures built, and the recipes at its ends. */
    public record Spread(double min, double low, double median, double high, double max, ResourceId lowest,
                         ResourceId highest) {
    }

    /** A refinement, how many structures broke it and the first few that did. */
    public record Broken(Refinement rule, int count, List<ResourceId> examples) {

        public Broken {
            examples = List.copyOf(examples);
        }
    }

    public Survey {
        inviable = Collections.unmodifiableNavigableMap(new TreeMap<>(inviable));
        measures = Collections.unmodifiableNavigableMap(new TreeMap<>(measures));
        broken = List.copyOf(broken);
    }

    /** Recipes of one shape, one per seed: seeds 0 to {@code seeds - 1}, spread over the whole of a long. */
    public static List<StructureRecipe> recipes(String type, int version, int width, int depth, int floors, int beds,
                                                String palette, int seeds) {
        var recipes = new ArrayList<StructureRecipe>();
        for (int seed = 0; seed < seeds; seed++) {
            recipes.add(new StructureRecipe(type, version, width, depth, floors, beds, palette, seed * 0x9E3779B97F4A7C15L));
        }
        return recipes;
    }

    /** Draws every recipe and counts. */
    public static Survey of(List<StructureRecipe> recipes, List<Refinement> rules) {
        var inviable = new TreeMap<String, Integer>();
        var values = new TreeMap<String, List<Reading>>();
        var counts = new int[rules.size()];
        var examples = new ArrayList<List<ResourceId>>();
        rules.forEach(rule -> examples.add(new ArrayList<>()));
        var grids = new LinkedHashSet<Grid>();
        int built = 0;
        for (var recipe : recipes) {
            var outcome = Structures.generate(recipe);
            if (outcome instanceof Outcome.Inviable given) {
                inviable.merge(given.phase() + ": " + reason(given.reason()), 1, Integer::sum);
                continue;
            }
            var plan = ((Outcome.Built) outcome).plan();
            built++;
            grids.add(plan.grid());
            var measured = Measures.of(plan);
            measured.forEach((name, value) -> values.computeIfAbsent(name, unused -> new ArrayList<>())
                    .add(new Reading(value, recipe.id())));
            for (int index = 0; index < rules.size(); index++) {
                if (rules.get(index).broken(measured).isPresent()) {
                    counts[index]++;
                    if (examples.get(index).size() < EXAMPLES) {
                        examples.get(index).add(recipe.id());
                    }
                }
            }
        }
        var spreads = new TreeMap<String, Spread>();
        values.forEach((name, readings) -> spreads.put(name, spread(readings)));
        var broken = new ArrayList<Broken>();
        for (int index = 0; index < rules.size(); index++) {
            if (counts[index] > 0) {
                broken.add(new Broken(rules.get(index), counts[index], examples.get(index)));
            }
        }
        return new Survey(recipes.size(), built, grids.size(), inviable, spreads, broken);
    }

    private record Reading(double value, ResourceId recipe) {
    }

    /** A flaw names its cell; reasons are counted by what went wrong, not where. */
    private static String reason(String reason) {
        int at = reason.indexOf(" at ");
        return at < 0 ? reason : reason.substring(0, at);
    }

    private static Spread spread(List<Reading> readings) {
        var sorted = new ArrayList<>(readings);
        sorted.sort(Comparator.comparingDouble(Reading::value));
        int last = sorted.size() - 1;
        return new Spread(sorted.getFirst().value(), sorted.get(last / 10).value(), sorted.get(last / 2).value(),
                sorted.get(last - last / 10).value(), sorted.getLast().value(), sorted.getFirst().recipe(),
                sorted.getLast().recipe());
    }

    /** The share of the recipes that gave a structure. */
    public double builtShare() {
        return asked == 0 ? 0 : (double) built / asked;
    }

    /**
     * The survey as lines of text: the totals, why recipes gave nothing, each measure's lowest,
     * tenth, middle, ninetieth and highest value with the recipes at both ends, and the broken
     * refinements with recipes to look at.
     */
    public List<String> report() {
        var lines = new ArrayList<String>();
        lines.add("%d recipes, %d built (%s%%), %d different".formatted(asked, built, number(100 * builtShare()), different));
        inviable.forEach((reason, count) -> lines.add("  gave nothing, %s: %d".formatted(reason, count)));
        measures.forEach((name, spread) -> lines.add("  %-18s %8s %8s %8s %8s %8s  lowest %s, highest %s".formatted(name,
                number(spread.min()), number(spread.low()), number(spread.median()), number(spread.high()),
                number(spread.max()), spread.lowest(), spread.highest())));
        if (broken.isEmpty()) {
            lines.add("  every refinement holds");
        }
        for (var found : broken) {
            lines.add("  %s broken by %d (%s %s to %s; %s): %s".formatted(found.rule().name(), found.count(),
                    found.rule().measure(), number(found.rule().min()), number(found.rule().max()), found.rule().says(),
                    String.join(", ", found.examples().stream().map(ResourceId::toString).toList())));
        }
        return lines;
    }

    static String number(double value) {
        if (value == Double.MAX_VALUE) {
            return "any";
        }
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.2f", value);
    }
}
