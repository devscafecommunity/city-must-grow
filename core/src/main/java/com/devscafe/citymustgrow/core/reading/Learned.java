package com.devscafe.citymustgrow.core.reading;

import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import java.util.ArrayList;
import java.util.List;

/**
 * The sheet with the perks learned from books beside it (decision livros §5). A book's perk is
 * held, not taken: it changes what its effect is worth and quickens practice like any perk, but
 * spends no point and is never written into the sheet, which keeps the pair rules as they were.
 */
public final class Learned {

    private Learned() {
    }

    /** {@code sheet} as if it held {@code perks} too: for looking up effects, never to be saved. */
    public static Sheet withPerks(Sheet sheet, List<String> perks) {
        if (perks.isEmpty()) {
            return sheet;
        }
        var all = new ArrayList<>(sheet.perks());
        perks.stream().filter(perk -> !all.contains(perk)).forEach(all::add);
        return new Sheet(sheet.centiXp(), all, sheet.tallies());
    }

    /** {@code units} of {@code practice} learned with the books' perks counted; the sheet keeps only its own perks. */
    public static Sheet.Practised practise(Sheet sheet, List<String> perks, PerkTree tree, Practice practice, long units) {
        var practised = withPerks(sheet, perks).practise(tree, practice, units);
        var after = practised.sheet();
        return new Sheet.Practised(new Sheet(after.centiXp(), sheet.perks(), after.tallies()), practised.raised());
    }
}
