package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.Terms;
import java.util.List;

/**
 * A mercenary promoted along their troop's tree (decision mestre-da-caravana §4, after
 * arvores-de-tropas §4): with the experience their troop asks, the player may make them the next
 * troop of either branch for emeralds, the hire price of the new troop less the old one's (Trade
 * haggles it), and their wage becomes the new troop's (Leadership keeps it down). The experience
 * left over stays. A bandit won over has no tree: they stay what they are.
 */
public final class Promotion {

    private Promotion() {
    }

    /**
     * One troop a mercenary may become.
     *
     * @param to    the troop
     * @param price what it costs, in emeralds
     * @param wage  their daily wage then
     * @param ready whether they have the experience for it
     */
    public record Offer(Troop to, int price, int wage, boolean ready) {
    }

    /** The retinue and party after a promotion. */
    public record Promoted(Retinue retinue, Party party) {
    }

    /** What a mercenary of {@code troop} with {@code xp} may become, on {@code terms}; none at the top or off the tree. */
    public static List<Offer> offers(TroopTree tree, ResourceId troop, long xp, Terms terms) {
        return tree.troop(troop).filter(from -> !from.top()).map(from -> tree.branches(from).stream()
                .map(to -> new Offer(to, terms.price(Math.max(1, Terms.basePrice(to.tier()) - Terms.basePrice(from.tier()))),
                        terms.wage(Terms.baseWage(to.tier())), xp >= from.xp()))
                .toList()).orElse(List.of());
    }

    /** The mercenary {@code id}, of troop {@code from}, made into {@code offer}'s troop: the experience it asked is spent. */
    public static Promoted promote(Retinue retinue, Party party, String id, Offer offer, Troop from) {
        var progress = party.progress(id);
        var left = new Progress(Math.max(0, progress.xp() - from.xp()), progress.level(), progress.points(), progress.learned());
        return new Promoted(retinue.promote(id, offer.to().id(), offer.wage()), party.withProgress(id, left));
    }
}
