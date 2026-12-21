package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

/**
 * The people in a tavern in body («taberna viva»): one man for each band in today, standing; each
 * companion in today, sitting at a table; the travellers staying, standing. Who is in is the
 * tavern's (the week's bands and companions, today's {@code Presence}); the bodies are only its
 * picture: never saved with the world ({@link Actor#makeEphemeral}), given again when the tavern is
 * seen to and they are missing (a chunk loaded again, a restart), sent away when they are no longer in
 * (hired, gone for the day, the week over). As the retinue's bodies are.
 *
 * <p>A companion sits on an invisible seat (an item display with nothing to show) on their chair; a
 * seat left without its sitter (the chunk was saved with it) is taken away.
 */
public final class TavernFolk {

    /** Every body in a tavern carries this tag. */
    public static final String TAG = "citymustgrow.tavern_folk";
    /** Every seat carries this tag. */
    public static final String SEAT_TAG = "citymustgrow.tavern_seat";
    /** How far from the tavern strays are looked for. */
    private static final double STRAYS = 8;
    /** One who wandered this far from their spot walks back. */
    private static final double LEASH = 1.5;
    private static final long ORDERS = 120;

    /** What someone in a tavern is there for. */
    public enum Kind { BAND, COMPANION, VISITOR }

    /** Who a body is: in which tavern, what for, and which band, companion or visitor. */
    public record Who(VillageId tavern, Kind kind, String id) {

        String key() {
            return tavern.value() + "/" + kind + "/" + id;
        }
    }

    /** Someone who should be in a tavern now, and how they look and where they are. */
    public record Wanted(Who who, Persona persona, Component name, Optional<UUID> body, Optional<ActorView.Sex> sex, BlockPos at,
                         Optional<TavernRoom.Chair> chair) {
    }

    private final Map<String, Actor> bodies = new LinkedHashMap<>();
    private final Map<UUID, Who> byBody = new LinkedHashMap<>();

    /** Who the body {@code entity} is, if it is one of a tavern's people. */
    public Optional<Who> who(Entity entity) {
        return entity instanceof Actor && entity.getTags().contains(TAG) ? Optional.ofNullable(byBody.get(entity.getUUID()))
                : Optional.empty();
    }

    /** The body of {@code who}, if they have one alive. */
    public Optional<Actor> body(Who who) {
        return Optional.ofNullable(bodies.get(who.key())).filter(Entity::isAlive);
    }

    /** Every living body in the tavern of {@code tavern}. */
    public List<Actor> in(VillageId tavern) {
        var prefix = tavern.value() + "/";
        return bodies.entrySet().stream().filter(entry -> entry.getKey().startsWith(prefix)).map(Map.Entry::getValue)
                .filter(Entity::isAlive).toList();
    }

    /**
     * Sees to the tavern {@code tavern} in {@code level}: each wanted without a body gets one, each body
     * no longer wanted goes, each wandered off goes back to their spot, strays (bodies and seats this
     * does not know: a chunk saved with them) are taken away.
     */
    public void keep(ServerLevel level, TavernPlaces.Tavern tavern, List<Wanted> wanted) {
        var keys = wanted.stream().map(person -> person.who().key()).collect(Collectors.toSet());
        var prefix = tavern.id().value() + "/";
        bodies.entrySet().removeIf(entry -> {
            boolean gone = entry.getKey().startsWith(prefix) && (!keys.contains(entry.getKey()) || !entry.getValue().isAlive()
                    || entry.getValue().level() != level);
            if (gone) {
                dismiss(entry.getValue());
            }
            return gone;
        });
        sweep(level, tavern);
        for (var person : wanted) {
            var body = bodies.get(person.who().key());
            if (body == null) {
                var made = give(level, person);
                bodies.put(person.who().key(), made);
                byBody.put(made.getUUID(), person.who());
                continue;
            }
            stay(body, person);
        }
    }

    /** Every body and seat of the tavern goes (the system was switched off, the tavern is gone). */
    public void clear(VillageId tavern) {
        var prefix = tavern.value() + "/";
        bodies.entrySet().removeIf(entry -> {
            if (entry.getKey().startsWith(prefix)) {
                dismiss(entry.getValue());
                return true;
            }
            return false;
        });
    }

    /** The taverns that have bodies now. */
    public Set<VillageId> taverns() {
        return byBody.values().stream().map(Who::tavern).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private void dismiss(Actor body) {
        byBody.remove(body.getUUID());
        var seat = body.getVehicle();
        body.stopRiding();
        if (seat != null && seat.getTags().contains(SEAT_TAG)) {
            seat.discard();
        }
        body.discard();
    }

    /** Bodies and seats about the tavern that nobody here keeps: left by a chunk saved with them, or by a restart. */
    private void sweep(ServerLevel level, TavernPlaces.Tavern tavern) {
        var lot = tavern.lot();
        var box = new AABB(lot.origin().x(), lot.origin().y() - 2, lot.origin().z(), lot.maxX() + 1, lot.origin().y() + 12,
                lot.maxZ() + 1).inflate(STRAYS);
        level.getEntitiesOfClass(Actor.class, box, actor -> actor.getTags().contains(TAG) && !byBody.containsKey(actor.getUUID()))
                .forEach(Entity::discard);
        level.getEntitiesOfClass(Display.ItemDisplay.class, box, seat -> seat.getTags().contains(SEAT_TAG) && seat.getPassengers().isEmpty())
                .forEach(Entity::discard);
    }

    private static Actor give(ServerLevel level, Wanted person) {
        var body = new Actor(ActorType.get(), level);
        person.body().ifPresent(body::setUUID);
        var at = person.at();
        float yaw = person.chair().map(chair -> chair.facing().toYRot()).orElse(level.getRandom().nextFloat() * 360);
        body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        body.applyPersona(person.persona());
        body.makeEphemeral();
        body.addTag(TAG);
        // Not there to fight nor to be fought: a tavern is no battlefield.
        body.setInvulnerable(true);
        body.setCustomName(person.name());
        body.setCustomNameVisible(true);
        person.sex().ifPresent(body::sex);
        body.setYHeadRot(yaw);
        body.setYBodyRot(yaw);
        level.addFreshEntity(body);
        person.chair().ifPresent(chair -> sit(level, body, chair, yaw));
        return body;
    }

    /** Sits {@code body} on {@code chair}: on an invisible seat at the stair's top, facing the table. */
    private static void sit(ServerLevel level, Actor body, TavernRoom.Chair chair, float yaw) {
        var seat = EntityType.ITEM_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
        if (seat == null) {
            return;
        }
        seat.addTag(SEAT_TAG);
        seat.snapTo(chair.at().getX() + 0.5, chair.at().getY() + SEAT_HEIGHT, chair.at().getZ() + 0.5, yaw, 0);
        level.addFreshEntity(seat);
        body.startRiding(seat, true, false);
    }

    /** Where a sitter's seat is, over the chair's block: the top of a stair's lower half. */
    static final double SEAT_HEIGHT = 0.5;

    /** One standing who wandered off walks back to their spot; one sitting stays sat. */
    private static void stay(Actor body, Wanted person) {
        long until = body.level().getGameTime() + ORDERS;
        body.followOrdersUntil(until);
        if (person.chair().isPresent() || body.isPassenger()) {
            return;
        }
        var at = person.at();
        if (body.position().distanceTo(at.getBottomCenter()) > LEASH) {
            body.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.6);
        } else {
            body.getNavigation().stop();
        }
    }

    /** Whether {@code entity} is one of a tavern's people. */
    public static boolean tavernFolk(Entity entity) {
        return entity instanceof Actor && entity.getTags().contains(TAG);
    }
}
