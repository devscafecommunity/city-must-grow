package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractPacing;
import com.devscafe.citymustgrow.core.contract.DailyCaps;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * What every contract block entity needs from the running mod: the markets, the pace, the limits and
 * the daily ceilings (R1.22). Installed by {@link com.devscafe.citymustgrow.common.CityMustGrow}, so
 * a contract in a world without the mod's runtime simply does nothing.
 */
public final class ContractHub {

    /** Trades a player's contracts make together in a game day, at most. */
    public static final int OWNER_DAILY_TRADES = 72;
    /** Trades the contracts of one village make together in a game day, at most. */
    public static final int VILLAGE_DAILY_TRADES = 96;

    private static ContractHub current;

    private final Markets markets;
    private ContractPacing pacing = ContractPacing.DEFAULT;
    private ContractBook.Limits limits = ContractBook.Limits.DEFAULT;
    private final DailyCaps<UUID> perContract = new DailyCaps<>();
    private final DailyCaps<UUID> perOwner = new DailyCaps<>();
    private final DailyCaps<VillageId> perVillage = new DailyCaps<>();

    private ContractHub(Markets markets) {
        this.markets = Objects.requireNonNull(markets, "markets");
    }

    public static ContractHub install(Markets markets) {
        current = new ContractHub(markets);
        return current;
    }

    public static Optional<ContractHub> current() {
        return Optional.ofNullable(current);
    }

    public Markets markets() {
        return markets;
    }

    public ContractPacing pacing() {
        return pacing;
    }

    public ContractBook.Limits limits() {
        return limits;
    }

    /** Replaces the pace (GameTests trade far faster than a day allows); the daily ceilings stay. */
    public void pace(ContractPacing replacement) {
        pacing = Objects.requireNonNull(replacement, "pacing");
    }

    public void limit(ContractBook.Limits replacement) {
        limits = Objects.requireNonNull(replacement, "limits");
    }

    /** Spends one trade of the contract's, its owner's and its village's day; if any is used up, none is spent. */
    public boolean spend(UUID contract, UUID owner, VillageId village, long day) {
        if (!perContract.tryUse(contract, day, pacing.dailyTrades())) {
            return false;
        }
        if (!perOwner.tryUse(owner, day, OWNER_DAILY_TRADES)) {
            perContract.refund(contract, day);
            return false;
        }
        if (!perVillage.tryUse(village, day, VILLAGE_DAILY_TRADES)) {
            perContract.refund(contract, day);
            perOwner.refund(owner, day);
            return false;
        }
        return true;
    }

    /** The trade reserved by {@link #spend} did not happen. */
    public void refund(UUID contract, UUID owner, VillageId village, long day) {
        perContract.refund(contract, day);
        perOwner.refund(owner, day);
        perVillage.refund(village, day);
    }
}
