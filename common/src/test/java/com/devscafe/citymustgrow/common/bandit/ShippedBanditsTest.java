package com.devscafe.citymustgrow.common.bandit;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.PersonaFiles;
import com.devscafe.citymustgrow.common.config.ServerConfig;
import com.devscafe.citymustgrow.core.bandit.BanditKind;
import com.devscafe.citymustgrow.core.bandit.BanditSettings;
import com.devscafe.citymustgrow.core.bandit.Ledger;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

/** What the mod ships for its bandits (decision bandidos-e-desvantagem), read through vanilla; the config and the saves. */
class ShippedBanditsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Path SKINS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "textures",
            "entity", "people");
    private static final Pattern KEY = Pattern.compile("\"(citymustgrow\\.[^\"]+)\"\\s*:");

    private static MultiPackResourceManager resources() throws URISyntaxException {
        var anyFile = ShippedBanditsTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"), PackSource.BUILT_IN,
                Optional.empty()), root);
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack));
    }

    private static Set<String> keys(String language) throws IOException {
        var keys = new TreeSet<String>();
        var matcher = KEY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
        return keys;
    }

    @Test
    void every_bandit_troop_is_a_fighting_persona_of_its_kinds_health_in_the_bandits_outfit() throws URISyntaxException {
        try (var resources = resources()) {
            var personas = PersonaFiles.load(resources);
            for (var kind : BanditKind.values()) {
                var persona = personas.get(kind.persona());
                assertThat(persona).as(kind.persona().toString()).isNotNull();
                assertThat(persona.combatant()).as(kind + " fights").isTrue();
                assertThat(persona.maxHealth()).as(kind + " health").isEqualTo(kind.fighter().health());
                assertThat(persona.equipment()).as(kind + " holds a weapon").containsKey(EquipmentSlot.MAINHAND);
                assertThat(ActorView.outfitOf(kind.persona().path())).isEqualTo("bandit");
            }
        }
    }

    @Test
    void the_bandits_outfit_is_drawn_for_every_look() {
        assertThat(ActorView.OUTFITS).contains("bandit");
        for (int look = 0; look < ActorView.LOOKS; look++) {
            assertThat(SKINS.resolve("bandit_" + look + ".png")).exists();
        }
        assertThat(ActorView.outfitOf("guard")).isEqualTo("guard");
    }

    @Test
    void every_word_of_the_bandits_is_in_both_languages() throws IOException {
        var needed = new ArrayList<String>(List.of("citymustgrow.bandits.demand", "citymustgrow.bandits.attack",
                "citymustgrow.bandits.flee", "citymustgrow.bandits.rout", "citymustgrow.bandits.raid",
                "citymustgrow.bandits.hut.cleared", "citymustgrow.bandits.hut.name", "citymustgrow.bandits.band.name",
                "citymustgrow.map.kind.party.bandit_hut", "citymustgrow.map.kind.party.bandits"));
        for (var kind : BanditKind.values()) {
            needed.add("citymustgrow.persona." + kind.persona().path().replace('/', '.'));
        }
        assertThat(keys("en_us")).containsAll(needed);
        assertThat(keys("pt_pt")).containsAll(needed);
    }

    @Test
    void the_config_reads_and_writes_the_bandits_section() {
        assertThat(ServerConfig.DEFAULTS.bandits()).isEqualTo(BanditSettings.DEFAULT);
        var written = ServerConfig.DEFAULTS.toJson();
        assertThat(written.getAsJsonObject("bandits").get("enabled").getAsBoolean()).isTrue();
        assertThat(written.getAsJsonObject("systems").get("bandits").getAsBoolean()).isTrue();
        var problems = new ArrayList<String>();
        assertThat(ServerConfig.parse(written, problems::add)).isEqualTo(ServerConfig.DEFAULTS);
        assertThat(problems).isEmpty();
        var json = new JsonObject();
        var bandits = new JsonObject();
        bandits.addProperty("enabled", false);
        bandits.addProperty("most_per_day", 5);
        bandits.addProperty("base_permille", 2000);
        json.add("bandits", bandits);
        var read = ServerConfig.parse(json, problems::add).bandits();
        assertThat(read.enabled()).isFalse();
        assertThat(read.mostPerDay()).isEqualTo(5);
        assertThat(read.basePermille()).isEqualTo(BanditSettings.DEFAULT.basePermille());
        assertThat(problems).anyMatch(problem -> problem.contains("base_permille"));
    }

    @Test
    void the_bandits_world_survives_a_save() {
        var data = new BanditSavedData();
        var ana = new UUID(5, 6);
        data.put(ana, Ledger.NONE.met(1_200, 3));
        data.put(new BanditSavedData.Hut(42, new BlockPos(900, 70, -800), "taiga", BanditSavedData.HutState.STANDING, 77));
        data.put(new BanditSavedData.Hut(43, new BlockPos(1900, 60, -800), "plains", BanditSavedData.HutState.CLEARED, 78));
        data.raided("village-1", 9);
        var tag = BanditSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var read = BanditSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertThat(read.ledger(ana)).isEqualTo(new Ledger(1_200, 3, 1));
        assertThat(read.ledger(new UUID(1, 1))).isEqualTo(Ledger.NONE);
        assertThat(read.huts()).hasSize(2);
        assertThat(read.standing()).extracting(BanditSavedData.Hut::key).containsExactly(42L);
        assertThat(read.hut(42).orElseThrow().pos()).isEqualTo(new BlockPos(900, 70, -800));
        assertThat(read.lastRaid("village-1")).contains(9L);
        assertThat(BanditSavedData.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).result()).isEmpty();
        var bare = new CompoundTag();
        bare.putInt("format", 1);
        assertThat(BanditSavedData.CODEC.parse(NbtOps.INSTANCE, bare).getOrThrow().huts()).isEmpty();
    }

    @Test
    void a_bandit_persona_id_is_its_kinds() {
        assertThat(BanditKind.SEA_RAIDER.persona()).isEqualTo(ResourceId.parse("citymustgrow:bandit/sea_raider"));
    }
}
