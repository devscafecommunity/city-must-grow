package com.devscafe.citymustgrow.client.party;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;

/**
 * The words of the caravan master's screen (decision mestre-da-caravana): who each one is, what
 * they were told, how far they have come, and the orders one may give them, in table form so a
 * stance and its button never disagree.
 */
public final class PartyWords {

    static final String SEPARATOR = " \u00b7 ";

    /** An order the card offers: the act it sends and its lang key. */
    public record Order(PartyAct.Action action, String key) {
    }

    /** The orders the card offers a member, by what they were told: the stashed are called back, the others stashed. */
    private static final Map<PartyView.Stance, List<Order>> ORDERS = Map.of(
            PartyView.Stance.FOLLOW, List.of(new Order(PartyAct.Action.WAIT, "citymustgrow.party.order.wait"),
                    new Order(PartyAct.Action.STASH, "citymustgrow.party.order.stash")),
            PartyView.Stance.WAIT, List.of(new Order(PartyAct.Action.FOLLOW, "citymustgrow.party.order.follow"),
                    new Order(PartyAct.Action.STASH, "citymustgrow.party.order.stash")),
            PartyView.Stance.STASHED, List.of(new Order(PartyAct.Action.FOLLOW, "citymustgrow.party.order.recall")));

    private PartyWords() {
    }

    /** The orders the card offers someone who was told {@code stance}. */
    public static List<Order> orders(PartyView.Stance stance) {
        return ORDERS.get(stance);
    }

    /** What they were told: {@code citymustgrow.party.stance.<stance>}. */
    public static Component stance(PartyView.Stance stance) {
        return Component.translatable("citymustgrow.party.stance." + stance.name().toLowerCase(Locale.ROOT));
    }

    /** A troop's or a bandit's name, by its persona id. */
    public static Component troop(String id) {
        int colon = id.indexOf(':');
        var path = colon < 0 ? id : id.substring(colon + 1);
        if (path.startsWith("bandit/")) {
            return Component.translatable("citymustgrow.persona." + path.replace('/', '.'));
        }
        return VillageNames.job(id);
    }

    /** A companion by name; a mercenary as "<troop> (mercenary)". */
    public static Component name(PartyView.Member member) {
        return member.kind() == PartyView.Kind.COMPANION ? Component.literal(member.name())
                : Component.translatable("citymustgrow.tavern.mercenary", troop(member.troop()));
    }

    /** Their name in the list: a companion's own, a mercenary's troop. */
    public static Component rowName(PartyView.Member member) {
        return member.kind() == PartyView.Kind.COMPANION ? Component.literal(member.name()) : troop(member.troop());
    }

    /** What they are, under their name in the list: a companion's level or a mercenary's tier, and what they were told. */
    public static Component what(PartyView.Member member) {
        var kind = member.kind() == PartyView.Kind.COMPANION ? Component.translatable("citymustgrow.party.level", member.level())
                : Component.translatable("citymustgrow.party.tier", member.level());
        return Component.empty().append(kind).append(SEPARATOR).append(stance(member.stance()));
    }

    /** Under their name on the stage: a companion's troop, a mercenary's orders (their name is their troop). */
    public static Component onStage(PartyView.Member member) {
        return member.kind() == PartyView.Kind.COMPANION ? troop(member.troop()) : stance(member.stance());
    }

    /** Their experience against what their next level or promotion asks: "75/180 xp", "ready", "top". */
    public static Component experience(PartyView.Member member) {
        if (member.xpNext() <= 0) {
            return Component.translatable("citymustgrow.party.xp.top", member.xp());
        }
        if (member.kind() == PartyView.Kind.MERCENARY && member.xp() >= member.xpNext()) {
            return Component.translatable("citymustgrow.party.xp.ready");
        }
        return Component.translatable("citymustgrow.party.xp", member.xp(), member.xpNext());
    }

    /** Their wage, with a note when stashed at half. */
    public static Component wage(PartyView.Member member) {
        return member.stance() == PartyView.Stance.STASHED ? Component.translatable("citymustgrow.party.wage.stashed", member.wage())
                : Component.translatable("citymustgrow.party.wage", member.wage());
    }

    /** Their health, or "in the caravan" with no body. */
    public static Component health(PartyView.Member member) {
        if (member.stance() == PartyView.Stance.STASHED) {
            return Component.translatable("citymustgrow.party.in_caravan");
        }
        return member.health() < 0 ? Component.translatable("citymustgrow.party.coming")
                : Component.translatable("citymustgrow.party.health", member.health(), member.maxHealth());
    }

    /** Their health (or where they are) and their wage, on one line of the card. */
    public static Component healthAndWage(PartyView.Member member) {
        return Component.empty().append(health(member)).append(SEPARATOR).append(wage(member));
    }

    /** A companion's experience and the points they have to spend, on one line of the card. */
    public static Component experienceAndPoints(PartyView.Member member) {
        return Component.empty().append(experience(member)).append(SEPARATOR)
                .append(Component.translatable("citymustgrow.party.points", member.points()));
    }

    /** A skill and its level, short: "Combat 11". */
    public static Component skill(PartyView.Skill skill) {
        return Component.translatable("citymustgrow.tavern.skill", Component.translatable("citymustgrow.sheet.skill." + skill.skill()),
                skill.level());
    }

    /** Why a promotion may not be had now, or what it gives. */
    public static Component upgradeTip(PartyView.Upgrade upgrade, int purse) {
        if (!upgrade.ready()) {
            return Component.translatable("citymustgrow.party.promote.not_ready");
        }
        return purse < upgrade.price() ? Component.translatable("citymustgrow.party.promote.purse", upgrade.price())
                : Component.translatable("citymustgrow.party.promote.tip", upgrade.tier(), upgrade.wage());
    }

    /** A prisoner, under their troop's name: their tier and days in bonds. */
    public static Component captive(PartyView.Captive captive) {
        return Component.translatable("citymustgrow.party.prisoner.line", captive.tier(), captive.days());
    }

    /** The button that asks a prisoner to join: with their chance, or that they were asked today. */
    public static Component recruit(PartyView.Captive captive) {
        return captive.askedToday() ? Component.translatable("citymustgrow.party.prisoner.asked")
                : Component.translatable("citymustgrow.party.prisoner.recruit", captive.recruitChance());
    }

    /** The button that ransoms a prisoner, with its price. */
    public static Component ransom(PartyView.Captive captive) {
        return Component.translatable("citymustgrow.party.prisoner.ransom", captive.ransom());
    }
}
