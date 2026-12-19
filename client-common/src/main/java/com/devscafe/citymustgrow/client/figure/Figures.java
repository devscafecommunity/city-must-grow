package com.devscafe.citymustgrow.client.figure;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.client.actor.ActorRenderState;
import com.devscafe.citymustgrow.client.actor.PeopleSkins;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.ui.widget.Figure;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Someone whole, in 3D, for a screen's {@link Figure} (decision ui-kit §figuras, after Mount &amp;
 * Blade): if their body is loaded on the client, that very body, as it is now, with what it wears
 * and holds and the beast it rides; if not (the census and the garrison list people far away), a body
 * of the client's own, never added to the world, dressed from what the server told
 * ({@link Face}, {@link Gear}). A rider is drawn on their beast; one whose persona rides
 * ({@link Gear#mount()}) is shown on it even while they walk.
 */
public final class Figures {

    /** The people's entity type: bodies made here for those far away are of it. */
    static final Identifier ACTOR = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "actor");
    /** Bodies made for those far away, kept while the level lasts: a figure is drawn every frame. */
    private static final int KEPT = 32;
    private static final float TICKS_PER_MS = 1 / 50f;

    private static final Map<Object, LivingEntity> MADE = new LinkedHashMap<>(KEPT, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Object, LivingEntity> eldest) {
            return size() > KEPT;
        }
    };
    private static ClientLevel madeIn;

    private Figures() {
    }

    /** Who a figure shows: a new one on the stage starts at rest again. */
    record Who(int entity, Face face) {
    }

    /** The figure of the person whose body is entity {@code entity} (or {@code -1}), of {@code face} wearing {@code gear}. */
    public static Optional<Figure.Model> of(int entity, Face face, Gear gear) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return Optional.empty();
        }
        var who = new Who(entity, face);
        var loaded = entity >= 0 ? level.getEntity(entity) : null;
        if (loaded instanceof LivingEntity body) {
            return Optional.of(model(who, body, face, gear, level, false));
        }
        if (!face.shown()) {
            return Optional.empty();
        }
        return made(level, new Made(face, gear), () -> dressed(level, face, gear))
                .map(body -> model(who, body, face, gear, level, true));
    }

    /** A body made for someone far away, by what they look like and wear. */
    private record Made(Face face, Gear gear) {
    }

    /** A beast made for a rider, by what it is, wears, and who rides it. */
    private record Steed(Gear.Mount mount, UUID rider) {
    }

    private static Figure.Model model(Who who, LivingEntity body, Face face, Gear gear, ClientLevel level, boolean made) {
        var state = posed(body, made);
        if (state instanceof ActorRenderState actor && face.shown()) {
            actor.skin = PeopleSkins.of(face);
        }
        float height = state.boundingBoxHeight;
        Optional<LivingEntity> vehicle = body.getVehicle() instanceof LivingEntity riding ? Optional.of(riding)
                : made(level, new Steed(gear.mount(), face.who()), () -> steed(level, gear.mount(), face.who()));
        if (vehicle.isEmpty() || !(state instanceof ActorRenderState rider)) {
            var size = FigureSize.standing(height);
            return new Figure.Model(who, state, size.height(), size.width(), size.rest());
        }
        var beast = vehicle.get();
        var mount = posed(beast, beast != body.getVehicle());
        rider.mount = mount;
        rider.seat = seat(body, beast);
        rider.isPassenger = true;
        var size = FigureSize.riding(rider.seat, height, mount.boundingBoxHeight, mount.boundingBoxWidth);
        return new Figure.Model(who, state, size.height(), size.width(), size.rest());
    }

    /**
     * How high {@code rider} sits above {@code beast}'s feet: where it really sits if it rides it,
     * else where vanilla would seat it (the beast's passenger point less the rider's own).
     */
    static float seat(LivingEntity rider, LivingEntity beast) {
        if (rider.getVehicle() == beast) {
            return (float) ((rider.getY() - beast.getY()) / Math.max(0.01f, beast.getScale()));
        }
        return (float) (beast.getPassengerRidingPosition(rider).y - beast.getY() - rider.getVehicleAttachmentPoint(beast).y);
    }

    /**
     * The body as the game draws it, posed for a portrait as the inventory poses the player: facing
     * the screen, at full light, of its unscaled size, without shadow, outline or name; standing
     * still. One made here breathes with the clock (its arms sway), as it never ticks.
     */
    static EntityRenderState posed(Entity body, boolean made) {
        var state = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(body).createRenderState(body, 1.0F);
        state.lightCoords = LightTexture.FULL_BRIGHT;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        if (made) {
            state.ageInTicks = Util.getMillis() * TICKS_PER_MS;
        }
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180;
            living.yRot = 0;
            living.xRot = 0;
            living.walkAnimationPos = 0;
            living.walkAnimationSpeed = 0;
            living.boundingBoxWidth /= living.scale;
            living.boundingBoxHeight /= living.scale;
            living.scale = 1;
        }
        if (state instanceof HumanoidRenderState humanoid) {
            humanoid.isPassenger = false;
        }
        return state;
    }

    /** The body kept under {@code key} for this level, made by {@code make} the first time. */
    private static Optional<LivingEntity> made(ClientLevel level, Object key,
                                               java.util.function.Supplier<Optional<LivingEntity>> make) {
        synchronized (MADE) {
            if (madeIn != level) {
                MADE.clear();
                madeIn = level;
            }
            var kept = MADE.get(key);
            if (kept != null) {
                return Optional.of(kept);
            }
            var fresh = make.get();
            fresh.ifPresent(body -> MADE.put(key, body));
            return fresh;
        }
    }

    /** One of the people, made on the client, wearing {@code gear}. */
    private static Optional<LivingEntity> dressed(ClientLevel level, Face face, Gear gear) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(ACTOR)
                .map(type -> type.create(level, EntitySpawnReason.LOAD))
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .map(body -> {
                    for (var slot : Gear.Slot.values()) {
                        body.setItemSlot(SLOTS.get(slot), stack(gear.worn(slot), slot == Gear.Slot.HEAD ? gear.dye() : Gear.UNDYED));
                    }
                    return body;
                });
    }

    /** The beast {@code mount} says, saddled and in its armor, of a coat its rider always has; none for none. */
    private static Optional<LivingEntity> steed(ClientLevel level, Gear.Mount mount, UUID rider) {
        if (!mount.shown()) {
            return Optional.empty();
        }
        return Optional.ofNullable(Identifier.tryParse(mount.entity()))
                .flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                .map(type -> type.create(level, EntitySpawnReason.LOAD))
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .map(beast -> {
                    if (beast instanceof AbstractHorse horse) {
                        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
                        horse.setItemSlot(EquipmentSlot.BODY, stack(mount.armor(), Gear.UNDYED));
                    }
                    if (beast instanceof Horse horse) {
                        horse.setComponent(DataComponents.HORSE_VARIANT, coat(rider));
                    }
                    return beast;
                });
    }

    /** The coat of a rider's horse: always the same for them. */
    static Variant coat(UUID rider) {
        var coats = Variant.values();
        return coats[Math.floorMod(rider.hashCode(), coats.length)];
    }

    private static final Map<Gear.Slot, EquipmentSlot> SLOTS = Map.of(Gear.Slot.MAINHAND, EquipmentSlot.MAINHAND,
            Gear.Slot.OFFHAND, EquipmentSlot.OFFHAND, Gear.Slot.HEAD, EquipmentSlot.HEAD, Gear.Slot.CHEST, EquipmentSlot.CHEST,
            Gear.Slot.LEGS, EquipmentSlot.LEGS, Gear.Slot.FEET, EquipmentSlot.FEET);

    /** The item {@code id} (empty: none), dyed {@code dye} if it takes dye. */
    static ItemStack stack(String id, int dye) {
        if (id.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var item = Optional.ofNullable(Identifier.tryParse(id)).flatMap(BuiltInRegistries.ITEM::getOptional);
        if (item.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var stack = new ItemStack(item.get());
        if (dye != Gear.UNDYED && stack.is(ItemTags.DYEABLE)) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(dye & 0xFFFFFF));
        }
        return stack;
    }
}
