package com.devscafe.citymustgrow.common.colony;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;

/**
 * The village trains its cartographer up to the level exploring needs (R2.22): once a day a
 * cartographer below {@link #TARGET_LEVEL} works through {@link #PAPER_PER_LESSON} paper from the
 * stock (the farmers make it from sugar cane, R1.11) and earns {@link #XP_PER_LESSON} villager
 * experience, as from a trade. The level-up itself is vanilla: the villager levels up a moment
 * later, with the new offers of that level, and no experience orb is dropped for anyone.
 */
public final class CartographerTraining {

    /** Lessons are given this often: once a day. */
    public static final long LESSON_TICKS = 24_000;
    /** Exploring needs a cartographer at this level (R2.24). */
    public static final int TARGET_LEVEL = 2;
    static final ResourceId PAPER = ResourceId.parse("paper");
    static final int PAPER_PER_LESSON = 4;
    /** Level 2 needs 10 experience: two days of lessons. */
    static final int XP_PER_LESSON = 5;

    private final ServerLevel level;
    private final VillageRepository villages;

    public CartographerTraining(ServerLevel level, VillageRepository villages) {
        this.level = level;
        this.villages = villages;
    }

    /** One lesson in every village whose cartographer still needs one and that has the paper for it. */
    public void lessons() {
        for (var village : villages.all()) {
            lesson(village);
        }
    }

    /** Whether the village's cartographer was given a lesson. */
    public boolean lesson(Village village) {
        var pupil = pupil(village);
        if (pupil == null || village.stockpile().amount(PAPER) < PAPER_PER_LESSON) {
            return false;
        }
        village.stockpile().withdrawUpTo(PAPER, PAPER_PER_LESSON);
        villages.save(village);
        pupil.notifyTrade(lessonOffer());
        return true;
    }

    /** The least trained cartographer near the center below the target level, not in a trade; null if none. */
    private Actor pupil(Village village) {
        var center = village.site().center();
        if (!level.hasChunk(center.x() >> 4, center.z() >> 4)) {
            return null;
        }
        int radius = LevelCartographers.RADIUS;
        var area = new AABB(center.x() - radius, center.y() - radius, center.z() - radius,
                center.x() + radius, center.y() + radius, center.z() + radius);
        return Townsfolk.around(level, area,
                        villager -> villager.getVillagerData().profession().is(VillagerProfession.CARTOGRAPHER)
                                && villager.getVillagerData().level() < TARGET_LEVEL
                                && villager.getTradingPlayer() == null && !villager.child())
                .stream()
                .min(Comparator.comparingInt(Actor::getVillagerXp))
                .orElse(null);
    }

    /** A paper trade worth the lesson's experience that rewards no orb (the constructor that takes that is private). */
    private static MerchantOffer lessonOffer() {
        var paper = new JsonObject();
        paper.addProperty("id", "minecraft:paper");
        paper.addProperty("count", PAPER_PER_LESSON);
        var offer = new JsonObject();
        offer.add("buy", paper);
        offer.add("sell", paper.deepCopy());
        offer.addProperty("maxUses", Integer.MAX_VALUE);
        offer.addProperty("rewardExp", false);
        offer.addProperty("xp", XP_PER_LESSON);
        return MerchantOffer.CODEC.parse(JsonOps.INSTANCE, offer).getOrThrow();
    }
}
