package com.devscafe.citymustgrow.common.census;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.VillagerLife;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Taking up an office with tools and leaving it (decision {@code villagers-oficios-e-governacao}
 * §3–4): a villager of the village becomes an actor of the office's persona where it stands, and
 * an actor that leaves the office becomes a villager again, with the trade it had: the actor keeps
 * what the villager was ({@link VillagerLife}: looks, profession, level, experience and offers), so
 * nothing a player built up with it is lost. The person is the same inhabitant of the census
 * throughout (name, family, home); only the body changes.
 *
 * <p>A villager a player has traded with is never asked to take up an office: its trades are the
 * player's work, and an office can be the death of it.
 */
public final class Offices {

    /** Shown over an enlisted actor: "&lt;name&gt;, &lt;persona&gt; of &lt;village&gt;". */
    public static final String PERSON_OF_VILLAGE = "citymustgrow.actor.person_of_village";
    private static final String OF_VILLAGE = "citymustgrow.actor.of_village";

    /** Offices besides the guards' that the village fills from its people: its spotter, its cleric, its gatherers and its builder. */
    public static final java.util.Set<ResourceId> PEOPLES_OFFICES = Inhabitant.CIVIL_OFFICES;

    private Offices() {
    }

    /** Whether the actor holds an office the village fills from its people: a fighter, or one of {@link #PEOPLES_OFFICES}. */
    public static boolean ofThePeople(Actor actor) {
        return actor.combatant() || actor.persona().filter(PEOPLES_OFFICES::contains).isPresent();
    }

    /** A grown villager of the village who could take up an office, and the villager standing for them. */
    public record Recruit(Inhabitant person, Villager villager) {
    }

    /**
     * The grown villagers of {@code village} in the world who could take up an office: those with no
     * trade first (unemployed, then nitwits), then the others, each group in the order they came.
     * Never one a player has traded with ({@link VillagerLife#traded}).
     */
    public static List<Recruit> recruits(ServerLevel level, Village village) {
        return village.census().enlistable(village.day()).stream()
                .flatMap(person -> person.body().map(level::getEntity).stream()
                        .filter(entity -> entity instanceof Villager villager && villager.isAlive() && !villager.isBaby()
                                && !VillagerLife.traded(villager))
                        .map(entity -> new Recruit(person, (Villager) entity)))
                .sorted(Comparator.comparingInt(recruit -> tradeRank(recruit.villager())))
                .toList();
    }

    /**
     * {@code recruit} takes up the office of {@code persona}: an actor of it stands where the villager
     * stood, bound to the same inhabitant, wearing their name; the villager is gone and its bed and
     * workstation are free. The caller still makes the actor serve the village.
     */
    public static Actor enlist(ServerLevel level, Village village, Recruit recruit, Persona persona) {
        var villager = recruit.villager();
        var trade = villager.getVillagerData().profession().unwrapKey()
                .filter(key -> !key.equals(VillagerProfession.NONE))
                .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()));
        var actor = Actor.spawn(level, persona, villager.blockPosition());
        actor.setYRot(villager.getYRot());
        actor.rememberLife(VillagerLife.of(villager));
        var census = village.census();
        var person = census.enlist(recruit.person().id(), persona.id(), trade);
        census.bind(person.id(), actor.getUUID());
        leave(villager);
        // What the village's forge made for its defense, if it has any (decision oficinas-vivas §2).
        Armory.outfit(actor, village);
        return actor;
    }

    /**
     * The serving inhabitant whose body is {@code actor} leaves the office: a villager with their
     * name and former trade stands where the actor stood, as it was when it took up the office if
     * the actor remembers ({@link Actor#formerLife}), else a novice of the trade the census has for
     * it. Empty (and nothing changes) if the actor is no inhabitant of {@code village} serving in an
     * office.
     */
    public static Optional<Villager> discharge(ServerLevel level, Village village, Actor actor) {
        var census = village.census();
        var person = census.byBody(actor.getUUID()).filter(Inhabitant::living).filter(Inhabitant::serving);
        if (person.isEmpty()) {
            return Optional.empty();
        }
        var villager = EntityType.VILLAGER.create(level, EntitySpawnReason.CONVERSION);
        if (villager == null) {
            return Optional.empty();
        }
        var at = actor.blockPosition();
        villager.snapTo(actor.getX(), actor.getY(), actor.getZ(), actor.getYRot(), 0);
        villager.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.CONVERSION, null);
        actor.formerLife().ifPresentOrElse(life -> life.giveBack(villager), () -> person.get().trade()
                .flatMap(trade -> BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.fromNamespaceAndPath(trade.namespace(), trade.path())))
                .ifPresent(profession -> villager.setVillagerData(villager.getVillagerData().withProfession(profession))));
        villager.setCustomName(Component.literal(person.get().fullName()));
        level.addFreshEntity(villager);
        var back = census.discharge(person.get().id());
        census.bind(back.id(), villager.getUUID());
        actor.discard();
        return Optional.of(villager);
    }

    /**
     * The name an actor of {@code person} wears: theirs, then what it showed before (its persona,
     * of its village). An actor named "&lt;persona&gt; of &lt;village&gt;" keeps both.
     */
    public static Component name(Inhabitant person, Component shown) {
        if (shown != null && shown.getContents() instanceof TranslatableContents contents) {
            if (contents.getKey().equals(OF_VILLAGE) && contents.getArgs().length == 2) {
                return Component.translatable(PERSON_OF_VILLAGE, person.fullName(), contents.getArgs()[0], contents.getArgs()[1]);
            }
            if (contents.getKey().equals(PERSON_OF_VILLAGE)) {
                return shown;
            }
        }
        return Component.literal(person.fullName());
    }

    /** The villager's bed, workstation and meeting point are free for others: it is gone. */
    private static void leave(Villager villager) {
        villager.releasePoi(MemoryModuleType.HOME);
        villager.releasePoi(MemoryModuleType.JOB_SITE);
        villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
        villager.releasePoi(MemoryModuleType.MEETING_POINT);
        villager.discard();
    }

    private static int tradeRank(Villager villager) {
        var profession = villager.getVillagerData().profession();
        if (profession.is(VillagerProfession.NONE)) {
            return 0;
        }
        return profession.is(VillagerProfession.NITWIT) ? 1 : 2;
    }
}
