package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * The village's own people (decision vida-social-e-gente-propria §4, phase 3): an {@link Actor} of
 * the persona {@link #ID} stands for every villager. It keeps a vanilla villager's trade (profession,
 * level, experience, offers: {@link VillagerLife}), lives by the {@link
 * com.devscafe.citymustgrow.core.village.DayPlan} (bed, workstation, bell) and is replaced for any
 * vanilla villager that enters the world ({@link VillagerSwap}).
 */
public final class Townsfolk {

    /** The persona of the people: no office of their own. */
    public static final ResourceId ID = ResourceId.of("citymustgrow", "townsfolk");
    /** Used when no data pack gives the persona: a villager's health, no equipment, never fights. */
    public static final Persona PERSONA = new Persona(ID, "citymustgrow.persona.townsfolk", ActorView.DEFAULT_CLOTHES_COLOR,
            Map.of(), 1.0F, 20, 1, false, Optional.empty());
    /** A child is this much of a grown one. */
    public static final float CHILD_SCALE = 0.5F;

    /** The outfit someone of a vanilla trade wears; anyone else the townsfolk's (the mod's own trades wear their own). */
    private static final Map<ResourceKey<VillagerProfession>, String> OUTFITS = Map.of(
            VillagerProfession.FARMER, "farmer",
            VillagerProfession.CLERIC, "cleric");

    private static volatile java.util.function.Supplier<Persona> persona = () -> PERSONA;

    private Townsfolk() {
    }

    /** The persona the people wear: the data pack's, if it gives one. */
    public static Persona persona() {
        return persona.get();
    }

    /** Where {@link #persona()} comes from (the mod's loaded personas). */
    public static void use(java.util.function.Supplier<Persona> loaded) {
        persona = loaded;
    }

    /** Whether {@code entity} is one of the people (no office): an actor of {@link #ID}. */
    public static boolean is(Entity entity) {
        return entity instanceof Actor actor && actor.townsfolk();
    }

    /** A grown one of the people, alive. */
    public static boolean grown(Entity entity) {
        return entity instanceof Actor actor && actor.townsfolk() && actor.isAlive() && !actor.child();
    }

    /** The people within {@code box}. */
    public static java.util.List<Actor> around(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box) {
        return around(level, box, actor -> true);
    }

    /** The people within {@code box} that {@code filter} accepts. */
    public static java.util.List<Actor> around(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box,
                                               java.util.function.Predicate<? super Actor> filter) {
        return level.getEntitiesOfClass(Actor.class, box, actor -> actor.townsfolk() && filter.test(actor));
    }

    /** The plain life of someone with no trade yet, of the plains' looks. */
    public static VillagerLife noTrade() {
        return new VillagerLife(new VillagerData(type(VillagerType.PLAINS), profession(VillagerProfession.NONE),
                VillagerData.MIN_VILLAGER_LEVEL), 0, new MerchantOffers());
    }

    public static Holder<VillagerProfession> profession(ResourceKey<VillagerProfession> key) {
        return BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(key);
    }

    public static Holder<VillagerType> type(ResourceKey<VillagerType> key) {
        return BuiltInRegistries.VILLAGER_TYPE.getOrThrow(key);
    }

    /** The profession's id, as the mod's other systems name trades ({@code minecraft:farmer}); empty for none. */
    public static Optional<ResourceId> tradeId(Holder<VillagerProfession> profession) {
        return profession.unwrapKey()
                .filter(key -> !key.equals(VillagerProfession.NONE))
                .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()));
    }

    /** The outfit someone of {@code profession} wears. */
    public static String outfit(Holder<VillagerProfession> profession) {
        var own = com.devscafe.citymustgrow.common.profession.OwnProfession.of(profession);
        if (own.isPresent()) {
            return own.get().outfit();
        }
        return profession.unwrapKey().map(OUTFITS::get).orElse(ActorView.DEFAULT_OUTFIT);
    }
}
