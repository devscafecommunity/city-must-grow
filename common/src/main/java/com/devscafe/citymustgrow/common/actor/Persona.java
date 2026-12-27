package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.bow.BowArming;
import com.devscafe.citymustgrow.core.weapon.Arming;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;

/**
 * Who an actor is: one generic entity type, many roles (guard, builder, settler, escort, envoy),
 * each defined by data pack ({@code data/<ns>/citymustgrow/persona/<name>.json}).
 *
 * <p>Everything visual travels on what vanilla already syncs (custom name, equipment, the
 * {@code scale} attribute) plus the clothes color: the client needs no copy of the personas.
 *
 * @param id              the file's id, e.g. {@code citymustgrow:guard}
 * @param nameKey         translation key of the name shown above the actor
 * @param clothesColor    RGB the robe and sleeves are dyed with
 * @param equipment       item per slot, visible and protecting like a player's
 * @param scale           vanilla {@code scale} attribute (rank, archetype)
 * @param maxHealth       vanilla {@code max_health}
 * @param attackDamage    vanilla {@code attack_damage}, before the held weapon's modifiers
 * @param combatant       whether it picks fights with hostiles (guards) or keeps out of them
 * @param ambientParticle shown around the actor now and then, if any
 * @param insignia        RGB a dyeable head item (leather helmet) is dyed with: rank and archetype at a glance (R3.26)
 * @param arms            slots that hold a weapon of ours instead of an item: family, material and quality; the parts
 *                        are each soldier's own (decision forja-e-armas §7)
 * @param movementSpeed   vanilla {@code movement_speed}, if not the actor's own (light troops are quicker)
 * @param steed           the beast it rides ({@link Steed}), if any
 * @param bows            slots that hold a bow of the fletcher's woods instead of an item (decision
 *                        arco-e-flecheiro §7)
 */
public record Persona(ResourceId id, String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment,
                      float scale, double maxHealth, double attackDamage, boolean combatant,
                      Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                      Optional<Double> movementSpeed, Optional<Steed> steed, Map<EquipmentSlot, Arming> arms,
                      Map<EquipmentSlot, BowArming> bows) {

    public Persona {
        equipment = Map.copyOf(equipment);
        arms = Map.copyOf(arms);
        bows = Map.copyOf(bows);
    }

    /** With vanilla items only. */
    public Persona(ResourceId id, String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment,
                   float scale, double maxHealth, double attackDamage, boolean combatant,
                   Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                   Optional<Double> movementSpeed, Optional<Steed> steed) {
        this(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle, insignia,
                movementSpeed, steed, Map.of(), Map.of());
    }

    /** On foot. */
    public Persona(ResourceId id, String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment,
                   float scale, double maxHealth, double attackDamage, boolean combatant,
                   Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                   Optional<Double> movementSpeed) {
        this(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle, insignia,
                movementSpeed, Optional.empty());
    }

    /** At the actor's own pace. */
    public Persona(ResourceId id, String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment,
                   float scale, double maxHealth, double attackDamage, boolean combatant,
                   Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia) {
        this(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle, insignia,
                Optional.empty());
    }

    /** Without an insignia. */
    public Persona(ResourceId id, String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment,
                   float scale, double maxHealth, double attackDamage, boolean combatant,
                   Optional<ParticleOptions> ambientParticle) {
        this(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle,
                Optional.empty());
    }
}
