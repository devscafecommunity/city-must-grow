package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Gears;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.core.defense.GuardOrder;
import com.devscafe.citymustgrow.core.defense.Threat;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.GarrisonPanel;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.VillageBook;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The garrison panel of a village ({@link GarrisonPanel}), shown at its strategist's table: its
 * people in its defense and the guards lent to it, as they are now, what each was last told, and
 * what threatens the village.
 */
final class Garrisons {

    /** Golems this close to the village's center count as its own. */
    static final int GOLEM_RADIUS = 48;

    private Garrisons() {
    }

    static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                            List<UUID> lent, MarketOffer.Anchor anchor) {
        return of(level, village, cap, report, lent, anchor, TroopTree.EMPTY, new TroopsSavedData());
    }

    /** With each soldier's troop: tier, experience, and the branches the player may choose among. */
    static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                            List<UUID> lent, MarketOffer.Anchor anchor, TroopTree tree, TroopsSavedData troops) {
        return of(level, village, cap, report, lent, anchor, tree, troops, office -> Optional.empty());
    }

    /**
     * With each soldier's troop, and what each wears and rides to be shown whole (decision ui-kit
     * §figuras): those far away as their persona ({@code personas}) dresses them.
     */
    static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                            List<UUID> lent, MarketOffer.Anchor anchor, Personas personas, TroopsSavedData troops) {
        return of(level, village, cap, report, lent, anchor, personas, troops, com.devscafe.citymustgrow.core.defense.GuardRecruitment.defaults());
    }

    /** As above, with {@code recruitment} to price the troops the player may hire outright for emeralds. */
    static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                            List<UUID> lent, MarketOffer.Anchor anchor, Personas personas, TroopsSavedData troops,
                            com.devscafe.citymustgrow.core.defense.GuardRecruitment recruitment) {
        return of(level, village, cap, report, lent, anchor, personas.tree(), troops,
                office -> office.isEmpty() ? Optional.empty() : personas.get(ResourceId.parse(office)), recruitable(recruitment));
    }

    /** One the village could hire outright for each archetype it fields, cheapest first, no two alike. */
    private static List<GarrisonPanel.Recruit> recruitable(com.devscafe.citymustgrow.core.defense.GuardRecruitment recruitment) {
        return recruitment.archetypes().stream().distinct()
                .map(archetype -> new GarrisonPanel.Recruit(archetype.toString(),
                        com.devscafe.citymustgrow.core.defense.GuardRecruitment.emeraldPrice(archetype)))
                .sorted(Comparator.comparingLong(GarrisonPanel.Recruit::price))
                .toList();
    }

    private static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                                    List<UUID> lent, MarketOffer.Anchor anchor, TroopTree tree, TroopsSavedData troops,
                                    Function<String, Optional<Persona>> personas) {
        return of(level, village, cap, report, lent, anchor, tree, troops, personas, List.of());
    }

    private static GarrisonPanel of(ServerLevel level, Village village, int cap, Optional<LevelDefense.Report> report,
                                    List<UUID> lent, MarketOffer.Anchor anchor, TroopTree tree, TroopsSavedData troops,
                                    Function<String, Optional<Persona>> personas, List<GarrisonPanel.Recruit> recruits) {
        Map<UUID, GuardOrder> orders = report.map(found -> found.guards().stream()
                        .collect(Collectors.toMap(GuardOrder::guard, Function.identity(), (first, second) -> first)))
                .orElse(Map.of());
        var guards = new ArrayList<GarrisonPanel.Guard>();
        village.census().livingPeople().stream()
                .filter(Inhabitant::inDefense)
                .sorted(Comparator.comparing(Inhabitant::fullName).thenComparing(person -> person.id().toString()))
                .forEach(person -> guards.add(seen(troop(guard(level, person.body(), person.fullName(),
                        person.office().map(Object::toString).orElse(""), false, orders, personas), person, tree, troops), person)));
        lent.forEach(id -> {
            var body = level.getEntity(id);
            if (body instanceof Actor actor) {
                guards.add(guard(level, Optional.of(id), actor.getName().getString(),
                        actor.persona().map(Object::toString).orElse(""), true, orders, personas));
            }
        });
        var center = village.site().center();
        var middle = new Vec3(center.x() + 0.5, center.y(), center.z() + 0.5);
        int golems = level.getEntitiesOfClass(IronGolem.class, new AABB(middle, middle).inflate(GOLEM_RADIUS, 32, GOLEM_RADIUS),
                Entity::isAlive).size();
        var kinds = new TreeMap<String, Long>();
        report.map(LevelDefense.Report::threats).orElse(List.of()).stream()
                .map(Threat::id)
                .map(level::getEntity)
                .filter(threat -> threat != null && threat.isAlive())
                .forEach(threat -> kinds.merge(BuiltInRegistries.ENTITY_TYPE.getKey(threat.getType()).toString(), 1L, Long::sum));
        var threats = kinds.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(kind -> new VillageBook.Count(kind.getKey(), kind.getValue()))
                .toList();
        var lately = new VillageBook.Lately((int) village.lately(Incidents.Kind.HOSTILES_SEEN),
                (int) village.lately(Incidents.Kind.HOSTILES_KILLED), (int) village.lately(Incidents.Kind.VILLAGERS_KILLED),
                (int) village.lately(Incidents.Kind.BUILDINGS_DAMAGED));
        return new GarrisonPanel(village.name(), cap, village.population(), report.map(LevelDefense.Report::alarm).orElse(false),
                guards, golems, threats, lately, anchor, recruits);
    }

    private static GarrisonPanel.Guard guard(ServerLevel level, Optional<UUID> id, String name, String office, boolean lent,
                                             Map<UUID, GuardOrder> orders, Function<String, Optional<Persona>> personas) {
        var order = id.map(orders::get).map(Garrisons::order).orElse("");
        var body = id.map(level::getEntity).filter(Entity::isAlive);
        var persona = personas.apply(office);
        if (body.isPresent() && body.get() instanceof LivingEntity living) {
            ItemStack held = living.getMainHandItem();
            String weapon = held.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
            int health = Math.round(100 * living.getHealth() / Math.max(1, living.getMaxHealth()));
            var guard = new GarrisonPanel.Guard(living.getId(), name, office, lent, order, weapon, living.getArmorValue(), health)
                    .withGear(Gears.of(living, persona));
            return living instanceof Actor actor ? guard.withFace(actor.face()) : guard;
        }
        return new GarrisonPanel.Guard(-1, name, office, lent, order, "", 0, 100).withGear(Gears.of(persona));
    }

    /**
     * One far away still shows the face they would wear (as the census shows them): their office's
     * outfit, of the sex their name says.
     */
    private static GarrisonPanel.Guard seen(GarrisonPanel.Guard guard, Inhabitant person) {
        if (guard.face().shown()) {
            return guard;
        }
        var outfit = person.office().map(office -> ActorView.outfitOf(office.path())).orElse(ActorView.DEFAULT_OUTFIT);
        return guard.withFace(new Face(outfit, person.body().orElse(person.id().value()), LevelCensus.sexOf(person)));
    }

    /** The guard with their troop's tier, experience and branches, if their office is a troop's. */
    private static GarrisonPanel.Guard troop(GarrisonPanel.Guard guard, Inhabitant person, TroopTree tree, TroopsSavedData troops) {
        var troop = person.office().flatMap(tree::troop);
        if (troop.isEmpty() || person.body().isEmpty()) {
            return guard;
        }
        var soldier = person.body().get();
        return new GarrisonPanel.Guard(guard.entity(), guard.name(), guard.office(), guard.lent(), guard.order(), guard.weapon(),
                guard.armor(), guard.health(), troop.get().tier(), (int) Math.min(Integer.MAX_VALUE, troops.xp(soldier)),
                (int) troop.get().xp(), troop.get().upgradesTo().stream().map(Object::toString).toList(),
                troops.choice(soldier).map(Object::toString).orElse("")).withFace(guard.face()).withGear(guard.gear());
    }

    /** {@code HoldRally} → {@code hold_rally}. */
    static String order(GuardOrder order) {
        return order.getClass().getSimpleName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }
}
