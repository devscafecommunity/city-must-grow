package com.devscafe.citymustgrow.common.profession;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Workshop;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The mod's own trades are whole (decision oficios-proprios): each has offers at every level, a
 * workstation with its model and drops, a job site any jobless villager takes, an outfit drawn for
 * every look, its names and its words in both languages, a workshop of the village that holds its
 * workstation, and (all but the bard) a production of the village's economy.
 */
class OwnProfessionsTest {

    private static final Path COMMON = Path.of("src", "main", "resources");
    private static final Path ASSETS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow");
    private static final Path DATA = COMMON.resolve(Path.of("data"));

    @BeforeAll
    static void bootstrap() {
        // The offers name items through the vanilla registries.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static java.util.Map<ResourceId, java.util.Map<Integer, List<OwnTrades.Offer>>> shippedOffers(List<String> problems)
            throws URISyntaxException {
        var anyFile = OwnProfessionsTest.class.getResource("/data/citymustgrow/citymustgrow/offers/baker.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            // The craftsmen's stalls sell the mod's own weapons, unknown to a game without the loaders: a
            // GameTest checks them (decision comercios §4).
            return OwnTrades.load(resources, problem -> {
                if (!problem.startsWith("offers of citymustgrow:stall/")) {
                    problems.add(problem);
                }
            });
        }
    }

    @Test
    void every_own_trade_has_offers_of_known_items_at_every_level() throws URISyntaxException {
        var problems = new ArrayList<String>();
        var offers = shippedOffers(problems);

        assertThat(problems).isEmpty();
        for (var own : OwnProfession.values()) {
            assertThat(offers).as(own.path()).containsKey(own.id());
            for (int level = OwnTrades.FIRST_LEVEL; level <= OwnTrades.LAST_LEVEL; level++) {
                var atLevel = offers.get(own.id()).get(level);
                // Two new offers at each level, as vanilla's villagers get: at least two to draw from.
                assertThat(atLevel).as(own.path() + " at level " + level).hasSizeGreaterThanOrEqualTo(2);
                for (var offer : atLevel) {
                    assertThat(offer.make()).as(own.path() + " " + offer).isPresent();
                }
            }
        }
    }

    @Test
    void offers_of_unknown_items_or_levels_are_reported_and_left_out() {
        var problems = new ArrayList<String>();
        var good = new OwnTrades.Offer(new OwnTrades.Ware(net.minecraft.resources.Identifier.parse("minecraft:wheat"), 20),
                Optional.empty(), new OwnTrades.Ware(net.minecraft.resources.Identifier.parse("minecraft:emerald"), 1), 16, 2, 0.05f);
        var bad = new OwnTrades.Offer(new OwnTrades.Ware(net.minecraft.resources.Identifier.parse("othermod:flour"), 4),
                Optional.empty(), new OwnTrades.Ware(net.minecraft.resources.Identifier.parse("minecraft:emerald"), 1), 16, 2, 0.05f);
        var file = new OwnTrades.OffersFile(java.util.Map.of("1", List.of(good, bad), "6", List.of(good)));

        var loaded = OwnTrades.assemble(java.util.Map.of(net.minecraft.resources.Identifier.parse("citymustgrow:baker"), file),
                problems::add);

        assertThat(loaded.get(ResourceId.parse("citymustgrow:baker")).get(1)).containsExactly(good);
        assertThat(loaded.get(ResourceId.parse("citymustgrow:baker"))).doesNotContainKey(6);
        assertThat(problems).hasSize(2);
        assertThat(good.make()).isPresent();
        assertThat(bad.make()).isEmpty();
    }

    @Test
    void every_own_trade_wears_an_outfit_drawn_for_every_look() {
        for (var own : OwnProfession.values()) {
            assertThat(ActorView.OUTFITS).as(own.path()).contains(own.outfit());
            for (int look = 0; look < ActorView.LOOKS; look++) {
                assertThat(ASSETS.resolve("textures/entity/people/" + own.outfit() + "_" + look + ".png")).as(own.path()).exists();
            }
        }
    }

    @Test
    void every_own_trade_is_named_and_speaks_of_its_work_in_both_languages() throws IOException {
        for (var language : List.of("pt_pt", "en_us")) {
            var words = net.minecraft.util.GsonHelper.parse(Files.readString(ASSETS.resolve("lang/" + language + ".json")));
            for (var own : OwnProfession.values()) {
                var keys = new ArrayList<>(List.of("block.citymustgrow." + own.station(), "entity.citymustgrow.villager." + own.path(),
                        "citymustgrow.job." + own.path()));
                for (int line = 0; line < 3; line++) {
                    keys.add("citymustgrow.talk.work.citymustgrow." + own.path() + "." + line);
                }
                for (var key : keys) {
                    assertThat(words.has(key)).as(language + " " + key).isTrue();
                }
            }
        }
    }

    @Test
    void every_workstation_has_its_model_drops_and_is_a_job_site_a_jobless_villager_takes() throws IOException {
        var jobSites = Files.readString(DATA.resolve("minecraft/tags/point_of_interest_type/acquirable_job_site.json"));
        var mineable = new StringBuilder();
        for (var tool : List.of("axe", "pickaxe", "hoe")) {
            mineable.append(Files.readString(DATA.resolve("minecraft/tags/block/mineable/" + tool + ".json")));
        }
        for (var own : OwnProfession.values()) {
            var station = own.station();
            assertThat(ASSETS.resolve("blockstates/" + station + ".json")).exists();
            assertThat(ASSETS.resolve("models/block/" + station + ".json")).exists();
            assertThat(ASSETS.resolve("items/" + station + ".json")).exists();
            assertThat(DATA.resolve("citymustgrow/loot_table/blocks/" + station + ".json")).exists();
            assertThat(DATA.resolve("citymustgrow/recipe/" + station + ".json")).exists();
            assertThat(jobSites).as(station).contains("\"citymustgrow:" + station + "\"");
            assertThat(mineable.toString()).as(station).contains("\"citymustgrow:" + station + "\"");
        }
    }

    @Test
    void the_village_raises_a_workshop_for_every_own_trade_and_all_but_the_bard_make_something() throws IOException {
        var palette = Palettes.find(Palettes.DEFAULT).orElseThrow();
        var stations = new TreeSet<ResourceId>();
        for (var kind : Workshop.values()) {
            kind.stations(kind.grades()).forEach(role -> stations.add(palette.block(role)));
        }
        var chains = new StringBuilder();
        try (var files = Files.list(DATA.resolve("citymustgrow/citymustgrow/chain"))) {
            for (var file : files.toList()) {
                chains.append(Files.readString(file));
            }
        }
        for (var own : OwnProfession.values()) {
            assertThat(stations).as(own.path()).contains(ResourceId.of("citymustgrow", own.station()));
            if (own != OwnProfession.BARD) {
                assertThat(chains.toString()).as(own.path()).contains("\"job\": \"" + own.id() + "\"");
            }
        }
        assertThat(OwnProfession.of(ResourceId.parse("citymustgrow:baker"))).contains(OwnProfession.BAKER);
        assertThat(OwnProfession.of(ResourceId.parse("minecraft:farmer"))).isEmpty();
    }
}
