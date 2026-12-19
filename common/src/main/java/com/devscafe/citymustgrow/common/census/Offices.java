package com.devscafe.citymustgrow.common.census;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.VillagerLife;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.work.GoverningTrades;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Taking up an office with tools and leaving it (decision {@code villagers-oficios-e-governacao}
 * §3–4): one of the village's people ({@link Townsfolk}) takes up the office's persona where it
 * stands, and an actor that leaves the office is one of the people again, with the trade it had: the
 * body is the same throughout (same UUID), and it keeps what it was as a villager ({@link VillagerLife}:
 * profession, level, experience and offers), so nothing a player built up with it is lost. The person
 * is the same inhabitant of the census throughout (name, family, home).
 *
 * <p>One a player has traded with is never asked to take up an office: its trades are the player's
 * work, and an office can be the death of it.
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

    /** A grown one of the village's people who could take up an office, and the body standing for them. */
    public record Recruit(Inhabitant person, Actor body) {
    }

    /**
     * The grown people of {@code village} in the world who could take up an office: those with no
     * trade first (unemployed, then nitwits), then the others, each group in the order they came.
     * Never one a player has traded with ({@link VillagerLife#traded}), nor the last librarian or
     * cartographer ({@link GoverningTrades}): without them the village builds nothing.
     */
    public static List<Recruit> recruits(ServerLevel level, Village village) {
        var grown = village.census().enlistable(village.day()).stream()
                .flatMap(person -> person.body().map(level::getEntity).stream()
                        .filter(Townsfolk::grown)
                        .map(entity -> new Recruit(person, (Actor) entity)))
                .sorted(Comparator.comparingInt(recruit -> tradeRank(recruit.body())))
                .toList();
        var askable = grown.stream().filter(recruit -> !VillagerLife.traded(recruit.body())).toList();
        return GoverningTrades.mayLeave(askable, grown, recruit -> Townsfolk.tradeId(recruit.body().getVillagerData().profession()));
    }

    /**
     * {@code recruit} takes up the office of {@code persona} where they stand: the same body, bound to
     * the same inhabitant, wearing their name; their bed and workstation are free. The caller still
     * makes the actor serve the village.
     */
    public static Actor enlist(ServerLevel level, Village village, Recruit recruit, Persona persona) {
        var actor = recruit.body();
        var trade = Townsfolk.tradeId(actor.getVillagerData().profession());
        actor.applyPersona(persona);
        var census = village.census();
        var person = census.enlist(recruit.person().id(), persona.id(), trade);
        census.bind(person.id(), actor.getUUID());
        // What the village's forge made for its defense, if it has any (decision oficinas-vivas §2).
        Armory.outfit(actor, village);
        return actor;
    }

    /**
     * The serving inhabitant whose body is {@code actor} leaves the office: one of the people again,
     * with their name and the trade they had ({@link Actor#formerLife}), else a novice of the trade the
     * census has for them. Empty (and nothing changes) if the actor is no inhabitant of {@code village}
     * serving in an office.
     */
    public static Optional<Actor> discharge(ServerLevel level, Village village, Actor actor) {
        var census = village.census();
        var person = census.byBody(actor.getUUID()).filter(Inhabitant::living).filter(Inhabitant::serving);
        if (person.isEmpty()) {
            return Optional.empty();
        }
        if (actor.formerLife().isEmpty()) {
            person.get().trade()
                    .flatMap(trade -> BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.fromNamespaceAndPath(trade.namespace(), trade.path())))
                    .ifPresent(profession -> actor.setVillagerData(actor.getVillagerData().withProfession(profession)));
        }
        actor.applyPersona(Townsfolk.persona());
        actor.clearHome();
        actor.setCustomName(Component.literal(person.get().fullName()));
        var back = census.discharge(person.get().id());
        census.bind(back.id(), actor.getUUID());
        return Optional.of(actor);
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

    private static int tradeRank(Actor actor) {
        var profession = actor.getVillagerData().profession();
        if (profession.is(VillagerProfession.NONE)) {
            return 0;
        }
        return profession.is(VillagerProfession.NITWIT) ? 1 : 2;
    }
}
