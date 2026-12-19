package com.devscafe.citymustgrow.core.progression;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One player's character sheet (decision ficha-do-jogador): the experience of each skill (kept in
 * hundredths, so slow practice adds up), the perks taken in the order they were taken, and how much
 * of each practice was done (the statistics). Immutable: practising and taking a perk give a new one.
 *
 * <p>Levels come from {@link XpCurve}; the main level is one plus a quarter of all skill levels.
 * Each {@link PerkTree.Tier} reached in a skill is one point for that skill's perks, and a tier's
 * pair allows one perk, so the points left are the tiers reached without a perk.
 */
public record Sheet(Map<Skill, Long> centiXp, List<String> perks, Map<Practice, Long> tallies) {

    public static final Sheet NEW = new Sheet(Map.of(), List.of(), Map.of());
    /** Skill levels per main level. */
    static final int LEVELS_PER_MAIN = 4;
    private static final long CENTI = 100;

    /** Whether a perk may be taken, and why not. */
    public enum Verdict { OK, UNKNOWN, TAKEN, PAIR_TAKEN, SKILL_TOO_LOW, MAIN_TOO_LOW }

    /** The sheet after some practice, and the skills that rose a level by it. */
    public record Practised(Sheet sheet, List<Skill> raised) {
    }

    /** The sheet after asking for a perk: the new one if {@code verdict} is {@link Verdict#OK}, else the same. */
    public record Taking(Verdict verdict, Sheet sheet) {
    }

    /** What a refusal looks at. */
    @FunctionalInterface
    private interface Check {
        boolean holds(Sheet sheet, PerkTree tree, Perk perk);
    }

    /** A refusal, checked in order: the first that holds is the answer. */
    private record Rule(Verdict verdict, Check check) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(Verdict.TAKEN, (sheet, tree, perk) -> sheet.perks.contains(perk.id())),
            new Rule(Verdict.PAIR_TAKEN, (sheet, tree, perk) -> sheet.pairTaken(tree, perk)),
            new Rule(Verdict.SKILL_TOO_LOW, (sheet, tree, perk) -> sheet.level(perk.skill()) < tier(perk).skillLevel()),
            new Rule(Verdict.MAIN_TOO_LOW, (sheet, tree, perk) -> sheet.mainLevel() < tier(perk).mainLevel()));

    public Sheet {
        centiXp = ordered(Skill.class, centiXp);
        perks = List.copyOf(perks);
        tallies = ordered(Practice.class, tallies);
    }

    private static <K extends Enum<K>> Map<K, Long> ordered(Class<K> type, Map<K, Long> values) {
        var copy = new EnumMap<K, Long>(type);
        values.forEach((key, value) -> {
            if (value != 0) {
                copy.put(key, value);
            }
        });
        return java.util.Collections.unmodifiableMap(copy);
    }

    /** Whole experience points of {@code skill}. */
    public long xp(Skill skill) {
        return centiXp.getOrDefault(skill, 0L) / CENTI;
    }

    public int level(Skill skill) {
        return XpCurve.level(xp(skill));
    }

    public XpCurve.Progress progress(Skill skill) {
        return XpCurve.progress(xp(skill));
    }

    /** Units done of {@code practice}, ever. */
    public long tally(Practice practice) {
        return tallies.getOrDefault(practice, 0L);
    }

    /** One plus a quarter of all skill levels. */
    public int mainLevel() {
        int levels = 0;
        for (var skill : Skill.values()) {
            levels += level(skill);
        }
        return 1 + levels / LEVELS_PER_MAIN;
    }

    /** How far the main level is towards the next: skill levels past it, of the four it asks. */
    public double mainProgress() {
        int levels = 0;
        for (var skill : Skill.values()) {
            levels += level(skill);
        }
        return (levels % LEVELS_PER_MAIN) / (double) LEVELS_PER_MAIN;
    }

    /** {@code units} of {@code practice} done: its skill learns its rate, quickened by that skill's apprentice perks. */
    public Practised practise(PerkTree tree, Practice practice, long units) {
        if (units <= 0) {
            return new Practised(this, List.of());
        }
        var skill = practice.skill();
        long gained = units * practice.hundredths() * (CENTI + xpBonus(tree, skill)) / CENTI;
        var xp = new EnumMap<Skill, Long>(Skill.class);
        xp.putAll(centiXp);
        xp.merge(skill, gained, Long::sum);
        var counts = new EnumMap<Practice, Long>(Practice.class);
        counts.putAll(tallies);
        counts.merge(practice, units, Long::sum);
        var after = new Sheet(xp, perks, counts);
        return new Practised(after, after.level(skill) > level(skill) ? List.of(skill) : List.of());
    }

    /** The extra share (percent) of experience {@code skill} learns: its own perks' {@link Effect#XP_GAIN}. */
    int xpBonus(PerkTree tree, Skill skill) {
        return taken(tree).stream().filter(perk -> perk.skill() == skill).mapToInt(perk -> perk.value(Effect.XP_GAIN)).sum();
    }

    /** The sum of {@code effect} over every perk taken. */
    public int modifier(PerkTree tree, Effect effect) {
        return taken(tree).stream().mapToInt(perk -> perk.value(effect)).sum();
    }

    private List<Perk> taken(PerkTree tree) {
        return perks.stream().map(tree::find).flatMap(Optional::stream).toList();
    }

    /** Points left for {@code skill}'s perks: the tiers reached without a perk taken in them. */
    public int points(PerkTree tree, Skill skill) {
        int reached = (int) PerkTree.TIERS.stream()
                .filter(tier -> level(skill) >= tier.skillLevel() && mainLevel() >= tier.mainLevel()).count();
        int spent = (int) taken(tree).stream().filter(perk -> perk.skill() == skill).count();
        return Math.max(0, reached - spent);
    }

    /** Points left over all skills. */
    public int points(PerkTree tree) {
        int points = 0;
        for (var skill : Skill.values()) {
            points += points(tree, skill);
        }
        return points;
    }

    /** Whether the perk {@code id} may be taken now. */
    public Verdict verdict(PerkTree tree, String id) {
        return tree.find(id).map(perk -> RULES.stream().filter(rule -> rule.check().holds(this, tree, perk)).map(Rule::verdict)
                .findFirst().orElse(Verdict.OK)).orElse(Verdict.UNKNOWN);
    }

    /** Takes the perk {@code id} if the rules allow it. */
    public Taking take(PerkTree tree, String id) {
        var verdict = verdict(tree, id);
        if (verdict != Verdict.OK) {
            return new Taking(verdict, this);
        }
        var more = new ArrayList<>(perks);
        more.add(id);
        return new Taking(Verdict.OK, new Sheet(centiXp, more, tallies));
    }

    private boolean pairTaken(PerkTree tree, Perk perk) {
        return taken(tree).stream().filter(other -> !other.id().equals(perk.id()))
                .anyMatch(other -> other.skill() == perk.skill() && other.tier() == perk.tier());
    }

    private static PerkTree.Tier tier(Perk perk) {
        return PerkTree.TIERS.get(Objects.checkIndex(perk.tier(), PerkTree.TIERS.size()));
    }
}
