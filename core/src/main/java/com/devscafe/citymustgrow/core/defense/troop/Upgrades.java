package com.devscafe.citymustgrow.core.defense.troop;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A soldier's upgrade (decision {@code arvores-de-tropas} §4): with the experience its troop asks
 * for, the village makes it into the next troop of its line on its next day, if its stock pays the
 * new troop's kit. All or nothing: a village short of one item pays nothing and waits.
 */
public final class Upgrades {

    /** What came of it: the troop it became and the experience left over. */
    public record Upgrade(Troop from, Troop to, long xpLeft) {
    }

    private Upgrades() {
    }

    /**
     * Upgrades a soldier of {@code troop} with {@code xp}, paying from {@code stock}: the branch of
     * {@link TroopTree#next}. Empty (and nothing paid) if it lacks experience, is at the top of its line
     * or the stock cannot pay.
     */
    public static Optional<Upgrade> upgrade(TroopTree tree, Troop troop, long xp, Map<TroopLine, Integer> garrison,
                                            Optional<ResourceId> choice, Stockpile stock) {
        if (troop.top() || xp < troop.xp()) {
            return Optional.empty();
        }
        return tree.next(troop, garrison, choice)
                .filter(next -> pay(stock, next.cost()))
                .map(next -> new Upgrade(troop, next, xp - troop.xp()));
    }

    /** Takes all of {@code cost} from {@code stock}, or nothing if it lacks any of it. */
    public static boolean pay(Stockpile stock, List<Price> cost) {
        var wanted = new TreeMap<ResourceId, Long>();
        cost.forEach(price -> wanted.merge(price.item(), price.amount(), Long::sum));
        if (wanted.entrySet().stream().anyMatch(item -> stock.amount(item.getKey()) < item.getValue())) {
            return false;
        }
        wanted.forEach((item, amount) -> stock.tryWithdraw(item, amount));
        return true;
    }
}
