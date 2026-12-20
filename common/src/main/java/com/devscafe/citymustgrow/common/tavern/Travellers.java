package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.tavern.Presence;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

/**
 * The travellers in the taverns («taberna viva»): what each says first, and the vanilla wandering
 * trader they replace. Each line is a lang key and its arguments, picked by the traveller, the
 * tavern and the day (the same all day, another tomorrow).
 */
public final class Travellers {

    /** The ways a traveller's greeting is said: {@code <key>.1} to {@code <key>.WAYS}. */
    static final int WAYS = 3;
    /** How far a trader's llamas are looked for. */
    private static final double LLAMAS = 16;
    private static final long WORDS = 0x574F5244L;

    private Travellers() {
    }

    /**
     * What {@code visitor} says first at the tavern of {@code tavern} on {@code day}: a greeting; a
     * bard the news of another village of the level (or that there is none); a merchant how many days
     * more they stay.
     */
    public static List<TavernTalk.Line> said(ServerLevel level, Visitor visitor, VillageId tavern, long day, long worldSeed) {
        var random = SimRandom.seeded(worldSeed ^ WORDS).fork(visitor.id().toString().hashCode())
                .fork(tavern.value().getLeastSignificantBits()).fork(day);
        var kind = visitor.kind().key();
        var lines = new ArrayList<TavernTalk.Line>();
        lines.add(line("citymustgrow.tavern.talk." + kind + ".greeting." + (random.nextInt(WAYS) + 1)));
        switch (visitor.kind()) {
            case BARD -> {
                var others = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                        .filter(village -> !village.id().equals(tavern))
                        .sorted(Comparator.comparing(village -> village.id().value()))
                        .toList();
                if (others.isEmpty()) {
                    lines.add(line("citymustgrow.tavern.talk.bard.no_news"));
                } else {
                    var village = others.get(random.nextInt(others.size()));
                    lines.add(line("citymustgrow.tavern.talk.bard.news." + (random.nextInt(WAYS) + 1), village.name(),
                            Integer.toString(village.level())));
                }
            }
            case MERCHANT -> lines.add(line("citymustgrow.tavern.talk.merchant.leaves", Long.toString(daysLeft(visitor, worldSeed,
                    tavern, day))));
            // WAVE1-LIVROS: the skill books of feat/livros join offers/visitor/bookseller.json (vanilla books until then),
            // and this line can name them.
            case BOOKSELLER -> lines.add(line("citymustgrow.tavern.talk.bookseller.books"));
        }
        return lines;
    }

    /** The days {@code visitor} stays at the tavern after {@code day} (0: they leave tonight). */
    static long daysLeft(Visitor visitor, long worldSeed, VillageId tavern, long day) {
        long left = 0;
        while (left < visitor.every() && Presence.visiting(visitor, worldSeed, tavern, day + left + 1)) {
            left++;
        }
        return left;
    }

    private static TavernTalk.Line line(String key, String... args) {
        return new TavernTalk.Line(key, List.of(args));
    }

    /**
     * The vanilla wandering trader the world's spawner sent (the one the level's data names), and
     * the llamas leashed to it, go: the taverns' travelling merchant comes in its place. One summoned
     * or hatched from an egg is none of this and stays.
     */
    public static boolean retireWanderingTrader(ServerLevel overworld) {
        var id = overworld.getServer().getWorldData().overworldData().getWanderingTraderId();
        if (id == null || !(overworld.getEntity(id) instanceof WanderingTrader trader)) {
            return false;
        }
        overworld.getEntitiesOfClass(TraderLlama.class, trader.getBoundingBox().inflate(LLAMAS),
                llama -> llama.getLeashHolder() == trader).forEach(TraderLlama::discard);
        trader.discard();
        return true;
    }
}
