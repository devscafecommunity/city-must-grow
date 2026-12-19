package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/**
 * The {@code citymustgrow:actor} entity type. Each loader builds it inside its own registration
 * window ({@link #create()}: NeoForge only allows it during its {@code RegisterEvent}), registers it
 * under {@link #KEY} and {@link #bind binds} it here for the rest of the mod.
 */
public final class ActorType {

    public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "actor"));

    private static EntityType<Actor> type;

    private ActorType() {
    }

    /**
     * Villager-sized; {@code MISC} like villagers, so it never counts against natural spawn caps.
     * Seated on a horse as a player is (the player's body: hips on the saddle, not feet).
     */
    public static EntityType<Actor> create() {
        return EntityType.Builder.of(Actor::new, MobCategory.MISC)
                .sized(0.6f, 1.95f)
                .eyeHeight(1.62f)
                .vehicleAttachment(net.minecraft.world.entity.Avatar.DEFAULT_VEHICLE_ATTACHMENT)
                .clientTrackingRange(10)
                .build(KEY);
    }

    public static void bind(EntityType<Actor> registered) {
        type = registered;
    }

    public static EntityType<Actor> get() {
        return Objects.requireNonNull(type, "citymustgrow:actor is not registered yet");
    }
}
