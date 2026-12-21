package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.bandit.BanditSavedData;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.bandit.HutSites;
import com.devscafe.citymustgrow.core.quest.Deed;
import com.devscafe.citymustgrow.core.quest.Objective;
import com.devscafe.citymustgrow.core.quest.Place;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestPlan;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.IntStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

/**
 * The errands' deeds out in the world (decision missoes §11), told to the missions
 * ({@link Quests#advance}): every second, where each player with a mission stands (and the letters
 * they carry) and the hideouts of their bounties found cleared; at each death, what the player
 * killed. And whether an errand can still be done: a hideout's site no hut could stand on, or a
 * neighbour village that is gone, fails it.
 */
public final class QuestDeeds {

    /** Players are looked at this often. */
    static final int EVERY = 20;

    private final Quests quests;

    public QuestDeeds(Quests quests) {
        this.quests = quests;
    }

    /** Loader hook, every server tick: once a second, every player with a mission is looked at. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) {
            return;
        }
        for (var player : server.getPlayerList().getPlayers()) {
            look(player);
        }
    }

    /** Where {@code player} stands, and the hideouts of their bounties, told to their missions. */
    public void look(ServerPlayer player) {
        var level = player.level();
        var active = Quests.data(level).log().active(player.getUUID());
        if (active.isEmpty() || player.isSpectator()) {
            return;
        }
        quests.advance(player, level, new Deed.Arrived(position(player), QuestLetters.carried(player)));
        var cleared = new TreeSet<Position>();
        for (var quest : active) {
            quests.plan(level, quest).ifPresent(plan -> sites(quest, plan).filter(site -> cleared(level, site)).forEach(cleared::add));
        }
        cleared.forEach(site -> quests.advance(player, level, new Deed.Cleared(site)));
    }

    /** Loader hook: {@code victim} died; if a player killed it, it counts for their missions. */
    public void died(LivingEntity victim, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player) || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        var kinds = new TreeSet<String>();
        kinds.add(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString());
        if (victim instanceof Enemy) {
            kinds.add(Objective.Slay.MONSTER);
        }
        if (Bandits.bandit(victim) || Foes.outlaw(victim)) {
            kinds.add(Objective.Slay.BANDIT);
            kinds.add(Objective.Slay.MONSTER);
        }
        quests.advance(player, level, new Deed.Slain(kinds, new Position(victim.getBlockX(), victim.getBlockY(), victim.getBlockZ())));
    }

    /** Whether {@code quest} can still be done in {@code level}: each of its steps still to do can. */
    static boolean possible(ServerLevel level, Quest quest, QuestPlan plan) {
        return IntStream.range(0, plan.steps().size()).filter(index -> !quest.done(index))
                .allMatch(index -> possible(level, quest, plan.steps().get(index).objective()));
    }

    private static boolean possible(ServerLevel level, Quest quest, Objective objective) {
        return switch (objective) {
            case Objective.Clear clear -> place(quest, clear.place()).map(site -> !unfit(level, site)).orElse(false);
            case Objective.Deliver deliver -> place(quest, deliver.place()).map(village -> standing(level, village)).orElse(false);
            case Objective.Talk talk -> true;
            case Objective.Bring bring -> true;
            case Objective.Reach reach -> true;
            case Objective.Slay slay -> true;
        };
    }

    private static Optional<Position> place(Quest quest, String name) {
        return Optional.ofNullable(quest.places().get(name)).map(Place::at);
    }

    /** The sites of the hideouts {@code quest} still asks to clear. */
    private static java.util.stream.Stream<Position> sites(Quest quest, QuestPlan plan) {
        return IntStream.range(0, plan.steps().size()).filter(index -> !quest.done(index))
                .mapToObj(index -> plan.steps().get(index).objective())
                .filter(Objective.Clear.class::isInstance).map(Objective.Clear.class::cast)
                .flatMap(clear -> place(quest, clear.place()).stream());
    }

    private static Optional<BanditSavedData.Hut> hut(ServerLevel level, Position site) {
        return Bandits.data(level).hut(HutSites.key(Math.floorDiv(site.x(), HutSites.REGION), Math.floorDiv(site.z(), HutSites.REGION)));
    }

    static boolean cleared(ServerLevel level, Position site) {
        return hut(level, site).filter(hut -> hut.state() == BanditSavedData.HutState.CLEARED).isPresent();
    }

    static boolean unfit(ServerLevel level, Position site) {
        return hut(level, site).filter(hut -> hut.state() == BanditSavedData.HutState.UNSUITABLE).isPresent();
    }

    /** Whether a village still has its center at {@code center}. */
    private static boolean standing(ServerLevel level, Position center) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .anyMatch(village -> QuestLeads.center(village).x() == center.x() && QuestLeads.center(village).z() == center.z());
    }

    private static Position position(ServerPlayer player) {
        return new Position(player.getBlockX(), player.getBlockY(), player.getBlockZ());
    }
}
