package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;

/**
 * Personas from data packs: {@code data/<ns>/citymustgrow/persona/<name>.json}, every field but
 * the name optional:
 * <pre>{@code
 * {"name": "citymustgrow.persona.guard", "clothes_color": "#3C5A8C",
 *  "equipment": {"mainhand": "minecraft:iron_sword", "head": "minecraft:iron_helmet"},
 *  "scale": 1.05, "max_health": 30, "attack_damage": 3, "combatant": true,
 *  "ambient_particle": {"type": "minecraft:happy_villager"}, "insignia": "#B02E26"}
 * }</pre>
 * Vanilla logs and skips files that do not parse; a persona's id is its file's id.
 */
public final class PersonaFiles {

    public static final FileToIdConverter PERSONAS = FileToIdConverter.json("citymustgrow/persona");
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 2.0f;
    public static final double DEFAULT_MAX_HEALTH = 20;
    public static final double DEFAULT_ATTACK_DAMAGE = 2;

    /** A persona file before it gets its id. */
    public record PersonaSpec(String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment, float scale,
                              double maxHealth, double attackDamage, boolean combatant,
                              Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia) {

        /** Without an insignia. */
        public PersonaSpec(String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment, float scale,
                           double maxHealth, double attackDamage, boolean combatant,
                           Optional<ParticleOptions> ambientParticle) {
            this(nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle,
                    Optional.empty());
        }

        Persona withId(ResourceId id) {
            return new Persona(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant,
                    ambientParticle, insignia);
        }
    }

    public static final Codec<PersonaSpec> PERSONA = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(PersonaSpec::nameKey),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("clothes_color", ActorView.DEFAULT_CLOTHES_COLOR)
                    .forGetter(PersonaSpec::clothesColor),
            Codec.unboundedMap(EquipmentSlot.CODEC, BuiltInRegistries.ITEM.byNameCodec())
                    .optionalFieldOf("equipment", Map.of()).forGetter(PersonaSpec::equipment),
            Codec.floatRange(MIN_SCALE, MAX_SCALE).optionalFieldOf("scale", 1.0f).forGetter(PersonaSpec::scale),
            Codec.doubleRange(1, 1024).optionalFieldOf("max_health", DEFAULT_MAX_HEALTH).forGetter(PersonaSpec::maxHealth),
            Codec.doubleRange(0, 2048).optionalFieldOf("attack_damage", DEFAULT_ATTACK_DAMAGE)
                    .forGetter(PersonaSpec::attackDamage),
            Codec.BOOL.optionalFieldOf("combatant", false).forGetter(PersonaSpec::combatant),
            ParticleTypes.CODEC.optionalFieldOf("ambient_particle").forGetter(PersonaSpec::ambientParticle),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("insignia").forGetter(PersonaSpec::insignia)
    ).apply(instance, PersonaSpec::new));

    private PersonaFiles() {
    }

    public static Map<ResourceId, Persona> load(ResourceManager resources) {
        var files = new HashMap<Identifier, PersonaSpec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, PERSONAS, JsonOps.INSTANCE, PERSONA, files);
        return assemble(files);
    }

    static Map<ResourceId, Persona> assemble(Map<Identifier, PersonaSpec> files) {
        var personas = new TreeMap<ResourceId, Persona>();
        files.forEach((file, spec) -> {
            var id = ResourceId.of(file.getNamespace(), file.getPath());
            personas.put(id, spec.withId(id));
        });
        return personas;
    }
}
