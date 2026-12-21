package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.commerce.LuxuryGoods;
import com.devscafe.citymustgrow.core.commerce.LuxuryTrade;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The trades' facade for the rest of the mod (decision comercios): their switch ({@code commerce} in
 * the config's {@code systems}), the villages' daily goods ({@link #daily}) and the Trade the
 * market's sales of goods from afar teach ({@link #sold}).
 */
public final class Commerce {

    /** The market's notice of a sale. */
    static final String SOLD = "citymustgrow.market.sold";

    private static volatile Predicate<ServerLevel> on = level -> true;

    private Commerce() {
    }

    /** Set once by the composition root: whether the trades run in a level. */
    public static void enabledBy(Predicate<ServerLevel> switchedOn) {
        on = switchedOn;
    }

    public static boolean on(ServerLevel level) {
        return on.test(level);
    }

    /** The villages' daily goods, for the simulator: runs for the villages {@code running} says. */
    public static LuxuryTrade daily(Predicate<Village> running) {
        return new LuxuryTrade(LuxuryGoods.STANDARD, running);
    }

    /**
     * The market told {@code player} how an order went at a village of {@code landscape}: a sale of a
     * good from afar (not made there) is a trade run, and its emeralds teach Trade once more.
     */
    public static void sold(ServerPlayer player, Landscape landscape, String notice, String item, long emeralds) {
        if (emeralds <= 0 || !SOLD.equals(notice) || !on(player.level())) {
            return;
        }
        ResourceId good;
        try {
            good = ResourceId.parse(item);
        } catch (IllegalArgumentException malformed) {
            return;
        }
        if (isRun(good, landscape)) {
            Sheets.practise(player, Practice.TRADE_RUN_EMERALD, emeralds);
        }
    }

    /** Whether selling {@code good} at a village of {@code landscape} is a trade run: a good of ours, made elsewhere. */
    static boolean isRun(ResourceId good, Landscape landscape) {
        return LuxuryGoods.STANDARD.find(good).isPresent() && !LuxuryGoods.STANDARD.isFrom(good, landscape);
    }
}
