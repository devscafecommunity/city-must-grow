package com.devscafe.citymustgrow.common.actor;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.mojang.serialization.JsonOps;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PersonaFilesTest {

    @BeforeAll
    static void bootstrap() {
        // Items and particle types resolve through the vanilla registries.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static PersonaFiles.PersonaSpec parse(String json) {
        return PersonaFiles.PERSONA.parse(JsonOps.INSTANCE, GsonHelper.parse(json)).getOrThrow();
    }

    @Test
    void only_the_name_is_required() {
        var spec = parse("""
                {"name": "citymustgrow.persona.settler"}""");

        assertThat(spec).isEqualTo(new PersonaFiles.PersonaSpec("citymustgrow.persona.settler",
                ActorView.DEFAULT_CLOTHES_COLOR, Map.of(), 1.0f, PersonaFiles.DEFAULT_MAX_HEALTH,
                PersonaFiles.DEFAULT_ATTACK_DAMAGE, false, Optional.empty()));
    }

    @Test
    void reads_the_insignia() {
        var spec = parse("""
                {"name": "citymustgrow.persona.archer", "insignia": "#2E7D32"}""");

        assertThat(spec.insignia().map(color -> color & 0xFFFFFF)).contains(0x2E7D32);
    }

    @Test
    void reads_every_field() {
        var spec = parse("""
                {"name": "citymustgrow.persona.guard", "clothes_color": "#3C5A8C",
                 "equipment": {"mainhand": "minecraft:iron_sword", "head": "minecraft:iron_helmet"},
                 "scale": 1.2, "max_health": 30, "attack_damage": 4, "combatant": true,
                 "ambient_particle": {"type": "minecraft:happy_villager"}}""");

        assertThat(spec.clothesColor() & 0xFFFFFF).isEqualTo(0x3C5A8C);
        assertThat(spec.equipment()).containsExactlyInAnyOrderEntriesOf(
                Map.of(EquipmentSlot.MAINHAND, Items.IRON_SWORD, EquipmentSlot.HEAD, Items.IRON_HELMET));
        assertThat(spec.scale()).isEqualTo(1.2f);
        assertThat(spec.maxHealth()).isEqualTo(30);
        assertThat(spec.attackDamage()).isEqualTo(4);
        assertThat(spec.combatant()).isTrue();
        assertThat(spec.ambientParticle()).hasValue(ParticleTypes.HAPPY_VILLAGER);
    }

    @Test
    void refuses_a_scale_out_of_range_or_an_unknown_item() {
        assertThat(PersonaFiles.PERSONA.parse(JsonOps.INSTANCE,
                GsonHelper.parse("{\"name\": \"x\", \"scale\": 5}")).isError()).isTrue();
        assertThat(PersonaFiles.PERSONA.parse(JsonOps.INSTANCE,
                GsonHelper.parse("{\"name\": \"x\", \"equipment\": {\"mainhand\": \"minecraft:no_such_item\"}}")).isError())
                .isTrue();
    }

    @Test
    void a_persona_is_named_after_its_file() {
        var personas = PersonaFiles.assemble(Map.of(Identifier.fromNamespaceAndPath("citymustgrow", "guard"),
                parse("{\"name\": \"citymustgrow.persona.guard\"}")));

        assertThat(personas).containsOnlyKeys(ResourceId.parse("citymustgrow:guard"));
        assertThat(personas.get(ResourceId.parse("citymustgrow:guard")).id()).isEqualTo(ResourceId.parse("citymustgrow:guard"));
    }

    @Test
    void ships_the_guard_archetypes_and_the_civil_personas_and_only_guards_fight() throws URISyntaxException {
        var anyFile = PersonaFilesTest.class.getResource("/data/citymustgrow/citymustgrow/persona/guard.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            // The bandits' personas are their own test's (ShippedBanditsTest).
            var personas = new java.util.TreeMap<>(PersonaFiles.load(resources));
            personas.keySet().removeIf(id -> id.path().startsWith("bandit/"));

            assertThat(personas).containsOnlyKeys(ResourceId.parse("citymustgrow:guard"),
                    ResourceId.parse("citymustgrow:builder"), ResourceId.parse("citymustgrow:settler"),
                    ResourceId.parse("citymustgrow:caravaneer"),
                    ResourceId.parse("citymustgrow:spotter"), ResourceId.parse("citymustgrow:cleric"),
                    ResourceId.parse("citymustgrow:archer"), ResourceId.parse("citymustgrow:heavy_guard"),
                    ResourceId.parse("citymustgrow:woodcutter"), ResourceId.parse("citymustgrow:farmer"),
                    ResourceId.parse("citymustgrow:miner"), ResourceId.parse("citymustgrow:tavern_keeper"),
                    ResourceId.parse("citymustgrow:bard"), ResourceId.parse("citymustgrow:bookseller"));
            assertThat(personas.values()).filteredOn(Persona::combatant).extracting(Persona::id)
                    .containsExactly(ResourceId.parse("citymustgrow:archer"), ResourceId.parse("citymustgrow:guard"),
                            ResourceId.parse("citymustgrow:heavy_guard"));
            assertThat(personas.get(ResourceId.parse("citymustgrow:archer")).bows())
                    .containsEntry(EquipmentSlot.MAINHAND, new com.devscafe.citymustgrow.core.bow.BowArming("ash", "plant_fiber", "common"));
            assertThat(personas.get(ResourceId.parse("citymustgrow:archer")).insignia().map(color -> color & 0xFFFFFF))
                    .contains(0x2E7D32);
            assertThat(personas.get(ResourceId.parse("citymustgrow:guard")).equipment())
                    .containsEntry(EquipmentSlot.MAINHAND, Items.IRON_SWORD);
        }
    }

    /** Decision forja-e-armas §7: a slot holds an item id, as ever, or a weapon of ours. */
    @Test
    void a_slot_of_equipment_is_an_item_or_a_weapon_of_ours_and_writes_back_the_same() {
        var spec = parse("""
                {"name": "x", "equipment": {"mainhand": {"weapon": {"family": "spear", "material": "poor_iron", "quality": "rusty"}},
                 "offhand": "minecraft:shield", "head": "minecraft:iron_helmet"}}
                """);
        assertThat(spec.equipment()).containsExactlyInAnyOrderEntriesOf(
                Map.of(EquipmentSlot.OFFHAND, Items.SHIELD, EquipmentSlot.HEAD, Items.IRON_HELMET));
        assertThat(spec.arms()).containsExactlyEntriesOf(Map.of(EquipmentSlot.MAINHAND,
                new com.devscafe.citymustgrow.core.weapon.Arming("spear", "poor_iron", "rusty")));
        var written = PersonaFiles.PERSONA.encodeStart(JsonOps.INSTANCE, spec).getOrThrow();
        assertThat(PersonaFiles.PERSONA.parse(JsonOps.INSTANCE, written).getOrThrow()).isEqualTo(spec);
        // The quality is common when left out; a weapon without a family is no persona.
        assertThat(parse("""
                {"name": "x", "equipment": {"mainhand": {"weapon": {"family": "mace", "material": "steel"}}}}
                """).arms().get(EquipmentSlot.MAINHAND).quality()).isEqualTo("common");
        assertThat(PersonaFiles.PERSONA.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"name": "x", "equipment": {"mainhand": {"weapon": {"material": "steel"}}}}
                """)).isError()).isTrue();
    }
}
