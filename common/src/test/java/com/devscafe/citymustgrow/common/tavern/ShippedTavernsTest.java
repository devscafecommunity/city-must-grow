package com.devscafe.citymustgrow.common.tavern;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.PersonaFiles;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.TavernGenerator;
import com.devscafe.citymustgrow.core.tavern.Companion;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What the mod ships for its taverns (decision tavernas-e-mercenarios), read through vanilla, and the taverns' saves. */
class ShippedTavernsTest {

    @BeforeAll
    static void bootstrap() {
        // The persona files resolve items through the vanilla registries.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern KEY = Pattern.compile("\"(citymustgrow\\.[^\"]+)\"\\s*:");
    private static final ResourceId TAVERN = ResourceId.parse("citymustgrow:tavern");

    private static MultiPackResourceManager resources() throws URISyntaxException {
        var anyFile = ShippedTavernsTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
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

    private static Map<String, Companion> shipped() throws URISyntaxException {
        var problems = new ArrayList<String>();
        try (var resources = resources()) {
            var companions = CompanionFiles.load(resources, problems::add);
            assertThat(problems).isEmpty();
            return companions;
        }
    }

    @Test
    void the_shipped_companions_are_eight_from_eight_cultures_each_in_a_troop_that_exists() throws URISyntaxException {
        var companions = shipped();
        try (var resources = resources()) {
            var loaded = PersonaFiles.loadAll(resources);
            assertThat(companions).hasSize(8);
            assertThat(companions.values()).extracting(Companion::culture).doesNotHaveDuplicates()
                    .allMatch(culture -> loaded.tree().culture(culture).isPresent());
            assertThat(companions.values()).allSatisfy(companion -> {
                assertThat(loaded.personas()).as(companion.id()).containsKey(companion.troop());
                assertThat(loaded.tree().troop(companion.troop()).map(troop -> troop.culture())).as(companion.id())
                        .hasValue(companion.culture());
                assertThat(companion.skills()).as(companion.id()).isNotEmpty();
                assertThat(companion.likes()).as(companion.id()).allMatch(companions::containsKey);
                assertThat(companion.dislikes()).as(companion.id()).allMatch(companions::containsKey);
                assertThat(companion.price()).isPositive();
            });
            // A dislike is felt both ways: two who cannot stand each other never ride together.
            companions.values().forEach(companion -> companion.dislikes().forEach(other ->
                    assertThat(companions.get(other).dislikes()).as(other + " and " + companion.id()).contains(companion.id())));
            // Men and women both.
            assertThat(companions.values()).anyMatch(Companion::woman).anyMatch(companion -> !companion.woman());
            assertThat(loaded.personas()).containsKey(Taverns.KEEPER);
        }
    }

    @Test
    void every_companion_has_an_origin_a_story_and_ways_in_both_languages() throws URISyntaxException, IOException {
        var companions = shipped();
        for (var language : List.of("en_us", "pt_pt")) {
            var keys = keys(language);
            companions.values().forEach(companion -> {
                assertThat(keys).as(language + " " + companion.id()).contains("citymustgrow.companion." + companion.id() + ".origin");
                for (int line = 1; line <= companion.story(); line++) {
                    assertThat(keys).as(language).contains("citymustgrow.companion." + companion.id() + ".story." + line);
                }
                assertThat(keys).as(language).doesNotContain("citymustgrow.companion." + companion.id() + ".story."
                        + (companion.story() + 1));
                companion.traits().forEach(trait -> assertThat(keys).as(language).contains("citymustgrow.companion.trait." + trait));
                companion.skills().keySet().forEach(skill -> assertThat(keys).contains("citymustgrow.sheet.skill." + skill.key()));
            });
            assertThat(keys).as(language).contains("citymustgrow.building.tavern", "citymustgrow.persona.tavern_keeper",
                    "citymustgrow.map.kind.party.tavern", "citymustgrow.map.kind.party.retinue");
            for (var verdict : com.devscafe.citymustgrow.core.tavern.Hiring.Verdict.values()) {
                assertThat(keys).as(language).contains("citymustgrow.tavern.verdict." + verdict.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        assertThat(keys("en_us").stream().filter(key -> key.startsWith("citymustgrow.companion.")).toList())
                .containsExactlyElementsOf(keys("pt_pt").stream().filter(key -> key.startsWith("citymustgrow.companion.")).toList());
    }

    @Test
    void a_companion_the_rules_refuse_is_skipped_and_the_others_kept() {
        var good = new CompanionFiles.Spec("Ana", ResourceId.parse("citymustgrow:plains"), true,
                ResourceId.parse("citymustgrow:troop/plains/footman"), 1, Map.of("combat", 4), List.of(), 10, 1, 1, List.of(), List.of());
        var unknownSkill = new CompanionFiles.Spec("Rui", ResourceId.parse("citymustgrow:plains"), false,
                ResourceId.parse("citymustgrow:troop/plains/footman"), 1, Map.of("juggling", 4), List.of(), 10, 1, 1, List.of(), List.of());
        var problems = new ArrayList<String>();
        var companions = CompanionFiles.assemble(Map.of(Identifier.parse("citymustgrow:ana"), good,
                Identifier.parse("citymustgrow:rui"), unknownSkill), problems::add);
        assertThat(companions).containsOnlyKeys("ana");
        assertThat(companions.get("ana").skill(Skill.COMBAT)).isEqualTo(4);
        assertThat(problems).hasSize(1).first().asString().contains("rui");
    }

    @Test
    void a_town_with_people_and_food_wants_a_tavern_and_a_village_does_not_yet() throws URISyntaxException {
        WorldContent content;
        try (var resources = resources()) {
            content = ContentLoader.load(resources, 2, problem -> { });
        }
        var tavern = content.buildings().stream().filter(type -> type.id().equals(TAVERN)).findFirst().orElseThrow();
        assertThat(tavern.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(tavern.generated()).hasValueSatisfying(asked -> {
            assertThat(asked.type()).isEqualTo(TavernGenerator.TYPE);
            assertThat(asked.floors()).isEqualTo(TavernGenerator.FLOORS);
        });
        var town = village(16, 40);
        town.raiseLevel(VillageLevel.TOWN);
        assertThat(VillageGrowth.needs(town, content.progression(), content.economy().diet())).extracting(BuildingType::id)
                .contains(TAVERN);
        // A village of the same people waits for its town.
        var village = village(16, 40);
        village.raiseLevel(VillageLevel.VILLAGE);
        assertThat(VillageGrowth.needs(village, content.progression(), content.economy().diet())).extracting(BuildingType::id)
                .doesNotContain(TAVERN);
        // Too few people for one; and one is enough.
        var few = village(10, 40);
        few.raiseLevel(VillageLevel.TOWN);
        assertThat(VillageGrowth.needs(few, content.progression(), content.economy().diet())).extracting(BuildingType::id)
                .doesNotContain(TAVERN);
        town.plan().add(new Lot(TAVERN, new Position(-900, 64, -900), 11, 13));
        assertThat(VillageGrowth.needs(town, content.progression(), content.economy().diet())).extracting(BuildingType::id)
                .doesNotContain(TAVERN);
        // What it asks is a tavern the generator draws, priced in materials.
        var recipe = Structures.design(new Brief(TavernGenerator.TYPE, TavernGenerator.FLOORS, 3, 9, 13, 11, 15, Palettes.DEFAULT,
                Long.MAX_VALUE, 5L)).orElseThrow();
        assertThat(Structures.emit(recipe).orElseThrow().blueprint().bill()).isNotEmpty();
    }

    private static Village village(int population, int homes) {
        var village = Village.found(new VillageId(new UUID(0, 77)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Teste", 1L, 0L);
        village.growPopulation(population);
        village.updateHomes(homes);
        village.stockpile().deposit(ResourceId.parse("bread"), 2_000);
        return village;
    }

    @Test
    void every_retinue_and_hired_band_survives_a_save_and_a_load() {
        var data = new TavernSavedData();
        var ana = new UUID(9, 1);
        var osk = new Companion("osk", "Osk", ResourceId.parse("citymustgrow:taiga"), false,
                ResourceId.parse("citymustgrow:troop/taiga/man_at_arms"), 3, Map.of(), List.of(), 60, 4, 1, List.of(), List.of());
        data.put(ana, Retinue.NONE.hire(ResourceId.parse("citymustgrow:troop/plains/footman"), 2, 2, 10).recruit(osk, 11));
        var tavern = new VillageId(new UUID(3, 3));
        data.hire(tavern, 4, 1);

        var tag = TavernSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var loaded = TavernSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();

        assertThat(loaded.retinue(ana)).isEqualTo(data.retinue(ana));
        assertThat(loaded.owner("osk")).hasValue(ana);
        assertThat(loaded.taken()).containsExactly("osk");
        assertThat(loaded.hired(tavern, 4, 1)).isTrue();
        assertThat(loaded.hired(tavern, 4, 0)).isFalse();
        assertThat(loaded.retinue(new UUID(9, 2))).isEqualTo(Retinue.NONE);
    }

    @Test
    void a_broken_follower_is_skipped_old_weeks_are_forgotten_and_an_empty_retinue_is_not_kept() {
        var data = new TavernSavedData();
        var ana = new UUID(9, 1);
        data.put(ana, Retinue.NONE.hire(ResourceId.parse("citymustgrow:troop/plains/footman"), 2, 2, 10));
        var tag = (CompoundTag) TavernSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        var members = (ListTag) tag.getListOrEmpty("retinues").getCompoundOrEmpty(0).get("members");
        members.getCompoundOrEmpty(0).putString("kind", "dragon");
        var loaded = TavernSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertThat(loaded.retinue(ana).members()).extracting(Retinue.Member::id).containsExactly("m1");

        var tavern = new VillageId(new UUID(3, 3));
        data.hire(tavern, 1, 0);
        data.hire(tavern, 2, 0);
        data.hire(tavern, 5, 2);
        assertThat(data.hired(tavern, 1, 0)).isFalse();
        assertThat(data.hired(tavern, 2, 0)).isFalse();
        assertThat(data.hired(tavern, 5, 2)).isTrue();
        data.put(ana, Retinue.NONE);
        assertThat(data.retinues()).isEmpty();
    }
}
