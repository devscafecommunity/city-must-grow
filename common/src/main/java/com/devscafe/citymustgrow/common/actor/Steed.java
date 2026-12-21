package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.protocol.Gear;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

/**
 * The beast a persona rides (decision arvores-de-tropas §11): a knight's warhorse in its armor. Shown
 * whole on the screens (the card, the census, the garrison, decision ui-kit §figuras), and ridden in
 * the world: the troop comes with its own horse of this type in this armor and rides it
 * ({@link com.devscafe.citymustgrow.common.cavalry.Cavalry}). In a persona or troop file:
 * <pre>{@code "mount": {"entity": "minecraft:horse", "armor": "minecraft:iron_horse_armor"}}</pre>
 *
 * @param entity the beast's entity type
 * @param armor  the armor it wears, if any
 */
public record Steed(EntityType<?> entity, Optional<Item> armor) {

    public static final Codec<Steed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("entity").forGetter(Steed::entity),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("armor").forGetter(Steed::armor)
    ).apply(instance, Steed::new));

    /** As the screens are told of it. */
    public Gear.Mount mount() {
        return new Gear.Mount(BuiltInRegistries.ENTITY_TYPE.getKey(entity).toString(),
                armor.map(item -> BuiltInRegistries.ITEM.getKey(item).toString()).orElse(""));
    }
}
