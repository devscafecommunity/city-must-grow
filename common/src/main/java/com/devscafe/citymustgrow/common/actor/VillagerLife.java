package com.devscafe.citymustgrow.common.actor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * What a villager was before it took up an office with tools: its looks, its trade and level, what
 * it learned from trading and what it sells. The actor standing for it keeps this, saved with it,
 * so the villager that comes back when it leaves the office is the one that went (decision
 * {@code villagers-oficios-e-governacao} §3: "guardando ... o ofício anterior").
 *
 * @param data   the villager's type (its biome's looks), profession and level
 * @param xp     the trading experience towards its next level
 * @param offers its trades as they stood, uses and all
 */
public record VillagerLife(VillagerData data, int xp, MerchantOffers offers) {

    public static final Codec<VillagerLife> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            VillagerData.CODEC.fieldOf("data").forGetter(VillagerLife::data),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(VillagerLife::xp),
            MerchantOffers.CODEC.optionalFieldOf("offers", new MerchantOffers()).forGetter(VillagerLife::offers)
    ).apply(instance, VillagerLife::new));

    /** The life of {@code villager} as it stands now. */
    public static VillagerLife of(Villager villager) {
        return new VillagerLife(villager.getVillagerData(), villager.getVillagerXp(), villager.getOffers().copy());
    }

    /** Whether a player ever traded with the villager: it has learned from trading, or risen above a novice. */
    public static boolean traded(Villager villager) {
        return villager.getVillagerXp() > 0 || villager.getVillagerData().level() > VillagerData.MIN_VILLAGER_LEVEL;
    }

    /** Whether a player ever traded with one of the people: as {@link #traded(Villager)}. */
    public static boolean traded(Actor actor) {
        var trade = actor.trade();
        return trade.xp() > 0 || trade.data().level() > VillagerData.MIN_VILLAGER_LEVEL;
    }

    /** {@code villager} takes up this life again. */
    public void giveBack(Villager villager) {
        villager.setVillagerData(data);
        villager.setVillagerXp(xp);
        if (!offers.isEmpty()) {
            villager.setOffers(offers.copy());
        }
    }
}
