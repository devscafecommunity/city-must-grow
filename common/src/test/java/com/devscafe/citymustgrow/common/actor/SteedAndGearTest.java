package com.devscafe.citymustgrow.common.actor;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.protocol.Gear;
import com.mojang.serialization.JsonOps;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The beast a persona is shown riding, and the gear the screens are told of (decision ui-kit §figuras). */
class SteedAndGearTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static PersonaFiles.PersonaSpec parse(String json) {
        return PersonaFiles.PERSONA.parse(JsonOps.INSTANCE, GsonHelper.parse(json)).getOrThrow();
    }

    @Test
    void a_persona_may_ride_a_beast_in_its_armor_or_go_on_foot() {
        var knight = parse("""
                {"name": "x", "mount": {"entity": "minecraft:horse", "armor": "minecraft:iron_horse_armor"}}""");
        var mule = parse("""
                {"name": "x", "mount": {"entity": "minecraft:mule"}}""");

        assertThat(knight.steed()).contains(new Steed(EntityType.HORSE, Optional.of(Items.IRON_HORSE_ARMOR)));
        assertThat(knight.steed().orElseThrow().mount()).isEqualTo(new Gear.Mount("minecraft:horse", "minecraft:iron_horse_armor"));
        assertThat(mule.steed().orElseThrow().mount()).isEqualTo(new Gear.Mount("minecraft:mule", ""));
        assertThat(parse("{\"name\": \"x\"}").steed()).as("on foot").isEmpty();
        assertThat(PersonaFiles.PERSONA.parse(JsonOps.INSTANCE, GsonHelper.parse("""
                {"name": "x", "mount": {"entity": "minecraft:dragonfly"}}""")).isError()).as("no such beast").isTrue();
    }

    @Test
    void far_away_someone_is_shown_in_their_personas_gear_on_its_steed_their_helmet_in_its_insignia() {
        var persona = new Persona(ResourceId.parse("citymustgrow:troop/plains/scout"), "x", 0,
                Map.of(EquipmentSlot.MAINHAND, Items.BOW, EquipmentSlot.HEAD, Items.LEATHER_HELMET,
                        EquipmentSlot.FEET, Items.LEATHER_BOOTS),
                1, 20, 2, true, Optional.empty(), Optional.of(0xD8B040), Optional.empty(),
                Optional.of(new Steed(EntityType.HORSE, Optional.of(Items.LEATHER_HORSE_ARMOR))));

        var gear = Gears.of(Optional.of(persona));

        assertThat(gear.worn()).containsExactly("minecraft:bow", "", "minecraft:leather_helmet", "", "", "minecraft:leather_boots");
        assertThat(gear.dye()).isEqualTo(0xD8B040);
        assertThat(gear.mount()).isEqualTo(new Gear.Mount("minecraft:horse", "minecraft:leather_horse_armor"));
        assertThat(Gears.of(Optional.empty())).as("no persona: nothing").isEqualTo(Gear.NONE);
    }

    @Test
    void no_insignia_no_dye_and_a_persona_on_foot_rides_nothing() {
        var persona = new Persona(ResourceId.parse("citymustgrow:guard"), "x", 0, Map.of(EquipmentSlot.HEAD, Items.IRON_HELMET),
                1, 20, 2, true, Optional.empty());

        assertThat(Gears.of(Optional.of(persona)).dye()).isEqualTo(Gear.UNDYED);
        assertThat(Gears.of(Optional.of(persona)).mounted()).isFalse();
        assertThat(Gears.of(Optional.of(persona)).worn(Gear.Slot.HEAD)).isEqualTo("minecraft:iron_helmet");
    }

    @Test
    void the_plains_knight_rides_an_armored_warhorse_and_the_open_lands_outriders_ride_too() throws URISyntaxException {
        var anyFile = SteedAndGearTest.class.getResource("/data/citymustgrow/citymustgrow/persona/guard.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        PersonaFiles.Loaded loaded;
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            loaded = PersonaFiles.loadAll(resources);
        }

        var knight = loaded.personas().get(ResourceId.parse("citymustgrow:troop/plains/knight"));
        assertThat(knight.steed()).contains(new Steed(EntityType.HORSE, Optional.of(Items.IRON_HORSE_ARMOR)));
        assertThat(Gears.of(Optional.of(knight)).worn(Gear.Slot.MAINHAND)).as("his sword in hand").isNotEmpty();
        assertThat(Gears.of(Optional.of(knight)).worn(Gear.Slot.OFFHAND)).as("his shield").isEqualTo("minecraft:shield");
        for (var culture : List.of("plains", "savanna")) {
            assertThat(loaded.personas().get(ResourceId.parse("citymustgrow:troop/" + culture + "/outrider")).steed())
                    .as(culture + "'s outrider rides").isPresent();
        }
        assertThat(loaded.personas().get(ResourceId.parse("citymustgrow:troop/taiga/outrider")).steed())
                .as("the forest's go on foot").isEmpty();
        assertThat(loaded.personas().get(ResourceId.parse("citymustgrow:troop/plains/footman")).steed()).isEmpty();
    }
}
