package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.bow.BowArming;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.troop.Culture;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopLine;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.core.weapon.Arming;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
 *  "ambient_particle": {"type": "minecraft:happy_villager"}, "insignia": "#B02E26", "movement_speed": 0.33,
 *  "mount": {"entity": "minecraft:horse", "armor": "minecraft:iron_horse_armor"}}
 * }</pre>
 * A slot of {@code equipment} holds an item id or a weapon of ours (decision {@code forja-e-armas} §7):
 * {@code "mainhand": {"weapon": {"family": "spear", "material": "poor_iron", "quality": "rusty"}}}.
 * Vanilla logs and skips files that do not parse; a persona's id is its file's id.
 *
 * <p>Troops (decision {@code arvores-de-tropas}) are personas too:
 * {@code data/<ns>/citymustgrow/troop/<culture>/<name>.json} has every persona field plus its place in
 * its culture's tree ({@code tier}, {@code line}, {@code role}, {@code upgrades_to}, {@code xp},
 * {@code cost}); its persona id is {@code <ns>:troop/<culture>/<name>}. Cultures are
 * {@code data/<ns>/citymustgrow/culture/<name>.json}.
 */
public final class PersonaFiles {

    public static final FileToIdConverter PERSONAS = FileToIdConverter.json("citymustgrow/persona");
    public static final FileToIdConverter TROOPS = FileToIdConverter.json("citymustgrow/troop");
    public static final FileToIdConverter CULTURES = FileToIdConverter.json("citymustgrow/culture");
    /** A troop's persona id is {@code <ns>:troop/<culture>/<name>}. */
    public static final String TROOP_PREFIX = "troop/";
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 2.0f;
    public static final double DEFAULT_MAX_HEALTH = 20;
    public static final double DEFAULT_ATTACK_DAMAGE = 2;

    /** A persona file before it gets its id. */
    public record PersonaSpec(String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment, float scale,
                              double maxHealth, double attackDamage, boolean combatant,
                              Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                              Optional<Double> movementSpeed, Optional<Steed> steed, Map<EquipmentSlot, Arming> arms,
                              Map<EquipmentSlot, BowArming> bows) {

        /** On foot, with vanilla items only. */
        public PersonaSpec(String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment, float scale,
                           double maxHealth, double attackDamage, boolean combatant,
                           Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                           Optional<Double> movementSpeed) {
            this(nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle, insignia,
                    movementSpeed, Optional.empty(), Map.of(), Map.of());
        }

        /** Without an insignia. */
        public PersonaSpec(String nameKey, int clothesColor, Map<EquipmentSlot, Item> equipment, float scale,
                           double maxHealth, double attackDamage, boolean combatant,
                           Optional<ParticleOptions> ambientParticle) {
            this(nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant, ambientParticle,
                    Optional.empty(), Optional.empty());
        }

        /** Every slot as the file says it: an item id, a weapon of ours or a bow of ours. */
        Map<EquipmentSlot, Either<Item, Either<Arming, BowArming>>> held() {
            var held = new java.util.EnumMap<EquipmentSlot, Either<Item, Either<Arming, BowArming>>>(EquipmentSlot.class);
            equipment.forEach((slot, item) -> held.put(slot, Either.left(item)));
            arms.forEach((slot, arm) -> held.put(slot, Either.right(Either.left(arm))));
            bows.forEach((slot, bow) -> held.put(slot, Either.right(Either.right(bow))));
            return held;
        }

        Persona withId(ResourceId id) {
            return new Persona(id, nameKey, clothesColor, equipment, scale, maxHealth, attackDamage, combatant,
                    ambientParticle, insignia, movementSpeed, steed, arms, bows);
        }
    }

    /** A troop file: its persona and its place in the tree. */
    public record TroopSpec(PersonaSpec persona, int tier, TroopLine line, boolean ranged, List<ResourceId> upgradesTo,
                            long xp, List<GuardRecruitment.Price> cost) {
    }

    /** A culture file before it gets its id. */
    public record CultureSpec(String nameKey, List<Landscape> landscapes, ResourceId recruit, List<ResourceId> founding,
                              ResourceId signature, Map<TroopLine, Integer> mix, Map<ResourceId, ResourceId> aliases,
                              int primary, int secondary) {

        Culture withId(ResourceId id) {
            return new Culture(id, landscapes, recruit, founding, signature, mix, aliases, primary, secondary);
        }
    }

    /** What the persona, troop and culture files hold: every persona (troops too) and the troop tree. */
    public record Loaded(Map<ResourceId, Persona> personas, TroopTree tree) {
    }

    /** {@code {"family": "spear", "material": "poor_iron", "quality": "rusty"}}; the quality is common when left out. */
    public static final Codec<Arming> ARMING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("family").forGetter(Arming::family),
            Codec.STRING.fieldOf("material").forGetter(Arming::material),
            Codec.STRING.optionalFieldOf("quality", "common").forGetter(Arming::quality)
    ).apply(instance, Arming::new));

    /** A slot that holds a weapon of ours: {@code {"weapon": {...}}} where an item id would be. */
    private static final Codec<Arming> ARMED = ARMING.fieldOf("weapon").codec();

    /** {@code {"wood": "ash", "string": "plant_fiber", "quality": "common"}} (decision arco-e-flecheiro §8). */
    public static final Codec<BowArming> BOWING = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("wood").forGetter(BowArming::wood),
            Codec.STRING.optionalFieldOf("string", "plant_fiber").forGetter(BowArming::string),
            Codec.STRING.optionalFieldOf("quality", "common").forGetter(BowArming::quality)
    ).apply(instance, BowArming::new));

    /** A slot that holds a bow of ours: {@code {"bow": {...}}} where an item id would be. */
    private static final Codec<BowArming> BOWED = BOWING.fieldOf("bow").codec();

    private static PersonaSpec spec(String nameKey, int clothesColor,
                                    Map<EquipmentSlot, Either<Item, Either<Arming, BowArming>>> held,
                                    float scale, double maxHealth, double attackDamage, boolean combatant,
                                    Optional<ParticleOptions> ambientParticle, Optional<Integer> insignia,
                                    Optional<Double> movementSpeed, Optional<Steed> steed) {
        var items = new java.util.EnumMap<EquipmentSlot, Item>(EquipmentSlot.class);
        var arms = new java.util.EnumMap<EquipmentSlot, Arming>(EquipmentSlot.class);
        var bows = new java.util.EnumMap<EquipmentSlot, BowArming>(EquipmentSlot.class);
        held.forEach((slot, what) -> what.ifLeft(item -> items.put(slot, item))
                .ifRight(armOrBow -> armOrBow.ifLeft(arm -> arms.put(slot, arm)).ifRight(bow -> bows.put(slot, bow))));
        return new PersonaSpec(nameKey, clothesColor, items, scale, maxHealth, attackDamage, combatant, ambientParticle,
                insignia, movementSpeed, steed, arms, bows);
    }

    public static final MapCodec<PersonaSpec> PERSONA_FIELDS = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(PersonaSpec::nameKey),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("clothes_color", ActorView.DEFAULT_CLOTHES_COLOR)
                    .forGetter(PersonaSpec::clothesColor),
            Codec.unboundedMap(EquipmentSlot.CODEC, Codec.either(BuiltInRegistries.ITEM.byNameCodec(), Codec.either(ARMED, BOWED)))
                    .optionalFieldOf("equipment", Map.of()).forGetter(PersonaSpec::held),
            Codec.floatRange(MIN_SCALE, MAX_SCALE).optionalFieldOf("scale", 1.0f).forGetter(PersonaSpec::scale),
            Codec.doubleRange(1, 1024).optionalFieldOf("max_health", DEFAULT_MAX_HEALTH).forGetter(PersonaSpec::maxHealth),
            Codec.doubleRange(0, 2048).optionalFieldOf("attack_damage", DEFAULT_ATTACK_DAMAGE)
                    .forGetter(PersonaSpec::attackDamage),
            Codec.BOOL.optionalFieldOf("combatant", false).forGetter(PersonaSpec::combatant),
            ParticleTypes.CODEC.optionalFieldOf("ambient_particle").forGetter(PersonaSpec::ambientParticle),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("insignia").forGetter(PersonaSpec::insignia),
            Codec.doubleRange(0.05, 1.0).optionalFieldOf("movement_speed").forGetter(PersonaSpec::movementSpeed),
            Steed.CODEC.optionalFieldOf("mount").forGetter(PersonaSpec::steed)
    ).apply(instance, PersonaFiles::spec));

    public static final Codec<PersonaSpec> PERSONA = PERSONA_FIELDS.codec();

    private static final Codec<GuardRecruitment.Price> PRICE = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(GuardRecruitment.Price::item),
            ExtraCodecs.POSITIVE_LONG.fieldOf("amount").forGetter(GuardRecruitment.Price::amount)
    ).apply(instance, GuardRecruitment.Price::new));

    private static final Codec<TroopLine> LINE = Codec.STRING.comapFlatMap(key -> {
        try {
            return DataResult.success(TroopLine.of(key));
        } catch (IllegalArgumentException unknown) {
            return DataResult.error(() -> "no troop line " + key);
        }
    }, TroopLine::key);

    private static final Codec<Landscape> LANDSCAPE = Codec.STRING.comapFlatMap(key -> {
        try {
            return DataResult.success(Landscape.valueOf(key.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException unknown) {
            return DataResult.error(() -> "no landscape " + key);
        }
    }, landscape -> landscape.name().toLowerCase(Locale.ROOT));

    /** {@code melee} or {@code ranged}: how it fights (a ranged troop holds a bow or a crossbow). */
    private static final Codec<Boolean> ROLE = Codec.STRING.comapFlatMap(role -> switch (role) {
        case "melee" -> DataResult.success(false);
        case "ranged" -> DataResult.success(true);
        default -> DataResult.error(() -> "no troop role " + role);
    }, ranged -> ranged ? "ranged" : "melee");

    public static final Codec<TroopSpec> TROOP = RecordCodecBuilder.create(instance -> instance.group(
            PERSONA_FIELDS.forGetter(TroopSpec::persona),
            Codec.intRange(1, Troop.MAX_TIER).fieldOf("tier").forGetter(TroopSpec::tier),
            LINE.fieldOf("line").forGetter(TroopSpec::line),
            ROLE.optionalFieldOf("role", false).forGetter(TroopSpec::ranged),
            VillageCodecs.RESOURCE_ID.listOf().optionalFieldOf("upgrades_to", List.of()).forGetter(TroopSpec::upgradesTo),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(TroopSpec::xp),
            PRICE.listOf().optionalFieldOf("cost", List.of()).forGetter(TroopSpec::cost)
    ).apply(instance, TroopSpec::new));

    public static final Codec<CultureSpec> CULTURE = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(CultureSpec::nameKey),
            LANDSCAPE.listOf().optionalFieldOf("landscapes", List.of()).forGetter(CultureSpec::landscapes),
            VillageCodecs.RESOURCE_ID.fieldOf("recruit").forGetter(CultureSpec::recruit),
            VillageCodecs.RESOURCE_ID.listOf(1, Integer.MAX_VALUE).fieldOf("founding").forGetter(CultureSpec::founding),
            VillageCodecs.RESOURCE_ID.fieldOf("signature").forGetter(CultureSpec::signature),
            Codec.unboundedMap(LINE, Codec.intRange(1, 100)).optionalFieldOf("mix", Map.of()).forGetter(CultureSpec::mix),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, VillageCodecs.RESOURCE_ID).optionalFieldOf("aliases", Map.of())
                    .forGetter(CultureSpec::aliases),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("primary", ActorView.DEFAULT_CLOTHES_COLOR).forGetter(CultureSpec::primary),
            ExtraCodecs.STRING_RGB_COLOR.optionalFieldOf("secondary", ActorView.DEFAULT_CLOTHES_COLOR).forGetter(CultureSpec::secondary)
    ).apply(instance, CultureSpec::new));

    private PersonaFiles() {
    }

    /** The persona files alone (no troops). */
    public static Map<ResourceId, Persona> load(ResourceManager resources) {
        var files = new HashMap<Identifier, PersonaSpec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, PERSONAS, JsonOps.INSTANCE, PERSONA, files);
        return assemble(files);
    }

    /** Personas, troops (as personas too) and cultures: what the server runs with. */
    public static Loaded loadAll(ResourceManager resources) {
        var troops = new HashMap<Identifier, TroopSpec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, TROOPS, JsonOps.INSTANCE, TROOP, troops);
        var cultures = new HashMap<Identifier, CultureSpec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, CULTURES, JsonOps.INSTANCE, CULTURE, cultures);
        return assemble(load(resources), troops, cultures);
    }

    static Map<ResourceId, Persona> assemble(Map<Identifier, PersonaSpec> files) {
        var personas = new TreeMap<ResourceId, Persona>();
        files.forEach((file, spec) -> {
            var id = ResourceId.of(file.getNamespace(), file.getPath());
            personas.put(id, spec.withId(id));
        });
        return personas;
    }

    /** {@code citymustgrow:plains/footman} (a troop file) → {@code citymustgrow:troop/plains/footman}. */
    public static ResourceId troopId(Identifier file) {
        return ResourceId.of(file.getNamespace(), TROOP_PREFIX + file.getPath());
    }

    static Loaded assemble(Map<ResourceId, Persona> plain, Map<Identifier, TroopSpec> troopFiles,
                           Map<Identifier, CultureSpec> cultureFiles) {
        var personas = new TreeMap<>(plain);
        var troops = new ArrayList<Troop>();
        new TreeMap<>(troopFiles).forEach((file, spec) -> {
            int slash = file.getPath().indexOf('/');
            if (slash <= 0) {
                com.devscafe.citymustgrow.common.CityMustGrow.LOG.warn("troop {} is in no culture's folder: skipped", file);
                return;
            }
            var id = troopId(file);
            var culture = ResourceId.of(file.getNamespace(), file.getPath().substring(0, slash));
            personas.put(id, spec.persona().withId(id));
            troops.add(new Troop(id, culture, spec.tier(), spec.line(), spec.ranged(), spec.upgradesTo(), spec.xp(), spec.cost()));
        });
        var cultures = new ArrayList<Culture>();
        new TreeMap<>(cultureFiles).forEach((file, spec) ->
                cultures.add(spec.withId(ResourceId.of(file.getNamespace(), file.getPath()))));
        var tree = new TroopTree(troops, cultures);
        tree.problems().forEach(problem -> com.devscafe.citymustgrow.common.CityMustGrow.LOG.warn("troop tree: {}", problem));
        return new Loaded(personas, tree);
    }
}
