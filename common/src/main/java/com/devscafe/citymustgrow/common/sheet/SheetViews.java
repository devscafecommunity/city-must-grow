package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.Perk;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import com.devscafe.citymustgrow.protocol.QuestView;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A sheet as the identity tag's screen shows it (decision ficha-do-jogador §7). */
public final class SheetViews {

    /** The statistics tab: each number and the practices it adds up. */
    record Tally(String key, List<Practice> practices) {
    }

    static final List<Tally> STATS = List.of(
            new Tally("kills", List.of(Practice.MELEE_KILL, Practice.ARROW_KILL)),
            new Tally("troop_kills", List.of(Practice.TROOP_KILL)),
            new Tally("ridden", List.of(Practice.RIDDEN_BLOCK)),
            new Tally("traded", List.of(Practice.TRADED_EMERALD)),
            new Tally("supervised", List.of(Practice.SUPERVISED_STEP)),
            new Tally("relation", List.of(Practice.RELATION_GAINED)),
            new Tally("quests", List.of(Practice.QUEST_DONE)));

    private static final Map<Sheet.Verdict, PlayerSheetView.State> STATES = Map.of(
            Sheet.Verdict.OK, PlayerSheetView.State.OPEN,
            Sheet.Verdict.TAKEN, PlayerSheetView.State.TAKEN,
            Sheet.Verdict.PAIR_TAKEN, PlayerSheetView.State.EXCLUDED,
            Sheet.Verdict.SKILL_TOO_LOW, PlayerSheetView.State.LOCKED,
            Sheet.Verdict.MAIN_TOO_LOW, PlayerSheetView.State.LOCKED,
            Sheet.Verdict.UNKNOWN, PlayerSheetView.State.LOCKED);

    private static final int THOUSANDTHS = 1000;

    private SheetViews() {
    }

    /** The key of the statistic that is a craft's rank ({@code craft.smith}); its value is the rank's place (1 apprentice to 3 master). */
    public static final String CRAFT = "craft.";

    public static PlayerSheetView of(String name, boolean enabled, Sheet sheet, PerkTree tree, List<QuestView> quests) {
        return of(name, enabled, sheet, tree, quests, Map.of());
    }

    /**
     * The same with the crafts the player has a rank in (decision aprendizes): each is a statistic
     * {@code craft.<id>} whose value is the rank's place, which the client words as a title.
     */
    public static PlayerSheetView of(String name, boolean enabled, Sheet sheet, PerkTree tree, List<QuestView> quests,
                                     Map<String, Integer> crafts) {
        var skills = Arrays.stream(Skill.values()).map(skill -> {
            var progress = sheet.progress(skill);
            return new PlayerSheetView.SkillLine(skill.key(), progress.level(), sheet.xp(skill), progress.into(), progress.span(),
                    sheet.points(tree, skill));
        }).toList();
        var perks = tree.perks().stream().map(perk -> line(sheet, tree, perk)).toList();
        var stats = new java.util.ArrayList<PlayerSheetView.Stat>();
        new java.util.TreeMap<>(crafts).forEach((craft, rank) -> stats.add(new PlayerSheetView.Stat(CRAFT + craft, rank)));
        STATS.forEach(tally -> stats.add(new PlayerSheetView.Stat(tally.key(),
                tally.practices().stream().mapToLong(sheet::tally).sum())));
        return new PlayerSheetView(name, enabled, sheet.mainLevel(), (int) Math.round(sheet.mainProgress() * THOUSANDTHS),
                sheet.points(tree), skills, perks, stats, quests);
    }

    private static PlayerSheetView.PerkLine line(Sheet sheet, PerkTree tree, Perk perk) {
        var tier = PerkTree.TIERS.get(perk.tier());
        var bonuses = perk.modifiers().stream().map(modifier -> new PlayerSheetView.Bonus(modifier.effect().key(),
                unit(modifier.effect()), modifier.value())).toList();
        return new PlayerSheetView.PerkLine(perk.id(), perk.skill().key(), perk.tier(), tier.skillLevel(), tier.mainLevel(),
                STATES.get(sheet.verdict(tree, perk.id())), bonuses);
    }

    private static PlayerSheetView.Unit unit(Effect effect) {
        return PlayerSheetView.Unit.valueOf(effect.unit().name().toUpperCase(Locale.ROOT));
    }
}
