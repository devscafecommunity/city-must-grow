package com.devscafe.citymustgrow.core.defense.troop;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * A soldier's upgrade (decision {@code arvores-de-tropas} §4): with the experience its troop asks
 * for, the village makes it into the next troop of its line on its next day, if its stock pays the
 * new troop's kit. All or nothing: a village short of one item pays nothing and waits.
 */
public final class Upgrades {

    /** A weapon's worth of iron in a troop's kit: what the village does not pay when its armoury holds the weapon. */
    public static final long WEAPON_IRON = 2;
    public static final ResourceId IRON = ResourceId.parse("minecraft:iron_ingot");

    /**
     * What came of it: the troop it became and the experience left over.
     *
     * @param armed whether its weapon comes from the village's armoury (the kit was paid without the weapon's iron)
     */
    public record Upgrade(Troop from, Troop to, long xpLeft, boolean armed) {

        public Upgrade(Troop from, Troop to, long xpLeft) {
            this(from, to, xpLeft, false);
        }

        /** What the village paid for it. */
        public List<Price> paid() {
            return armed ? withoutWeapon(to.cost()) : to.cost();
        }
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
        return upgrade(tree, troop, xp, garrison, choice, stock, next -> false);
    }

    /**
     * As {@link #upgrade}, with a village armoury (decision {@code forja-e-armas} §7): where
     * {@code armed} says the armoury holds the new troop's weapon, the kit is paid without the weapon's
     * iron ({@link #withoutWeapon}) and the upgrade says so; else in full, as ever, so a village with
     * no smith is never stuck.
     */
    public static Optional<Upgrade> upgrade(TroopTree tree, Troop troop, long xp, Map<TroopLine, Integer> garrison,
                                            Optional<ResourceId> choice, Stockpile stock, Predicate<Troop> armed) {
        if (troop.top() || xp < troop.xp()) {
            return Optional.empty();
        }
        var next = tree.next(troop, garrison, choice);
        if (next.isEmpty()) {
            return Optional.empty();
        }
        boolean fromArmoury = armed.test(next.get());
        var made = new Upgrade(troop, next.get(), xp - troop.xp(), fromArmoury);
        return pay(stock, made.paid()) ? Optional.of(made) : Optional.empty();
    }

    /** A kit without its weapon's iron: {@link #WEAPON_IRON} ingots less, and no iron line if none is left. */
    public static List<Price> withoutWeapon(List<Price> cost) {
        var left = new java.util.ArrayList<Price>();
        long waived = WEAPON_IRON;
        for (var price : cost) {
            if (price.item().equals(IRON) && waived > 0) {
                long off = Math.min(waived, price.amount());
                waived -= off;
                if (price.amount() > off) {
                    left.add(new Price(IRON, price.amount() - off));
                }
            } else {
                left.add(price);
            }
        }
        return List.copyOf(left);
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
