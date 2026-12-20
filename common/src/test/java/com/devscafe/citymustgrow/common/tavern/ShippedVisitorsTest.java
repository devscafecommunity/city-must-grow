package com.devscafe.citymustgrow.common.tavern;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.PersonaFiles;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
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

/**
 * The living tavern's shipped data («taberna viva»): the three travellers, each with a persona that
 * exists, wares to sell (but the bard), and a name in both languages; the keeper's tavern goods; a
 * file the rules refuse is reported and left out.
 */
class ShippedVisitorsTest {

    @BeforeAll
    static void bootstrap() {
        // The persona files resolve items through the vanilla registries.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");

    private static MultiPackResourceManager resources() throws URISyntaxException {
        var anyFile = ShippedVisitorsTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"), PackSource.BUILT_IN,
                Optional.empty()), root);
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack));
    }

    @Test
    void the_shipped_travellers_are_a_bard_a_bookseller_and_a_merchant_each_as_someone_who_exists() throws Exception {
        var problems = new ArrayList<String>();
        try (var resources = resources()) {
            var visitors = VisitorFiles.load(resources, problems::add);
            var personas = PersonaFiles.loadAll(resources).personas();
            // The craftsmen's stalls sell the mod's own weapons, unknown here: a GameTest checks them.
            var offers = OwnTrades.load(resources, problem -> {
                if (!problem.startsWith("offers of citymustgrow:stall/")) {
                    problems.add(problem);
                }
            });
            assertThat(problems).isEmpty();
            assertThat(visitors.values()).extracting(Visitor::kind)
                    .containsExactlyInAnyOrder(Visitor.Kind.BARD, Visitor.Kind.BOOKSELLER, Visitor.Kind.MERCHANT);
            for (var visitor : visitors.values()) {
                assertThat(personas).as(visitor.id().toString()).containsKey(visitor.persona());
                // Not every day: a traveller comes now and then.
                assertThat(visitor.chance()).as(visitor.id().toString()).isBetween(1, 99);
                boolean sells = visitor.kind() != Visitor.Kind.BARD;
                assertThat(offers.containsKey(VisitorFiles.wares(visitor.id()))).as(visitor.id() + " sells").isEqualTo(sells);
            }
            assertThat(offers.get(Taverns.KEEPER).get(OwnTrades.FIRST_LEVEL)).as("the keeper's tavern goods").hasSizeGreaterThanOrEqualTo(5);
            assertThat(visitors.keySet()).contains(ResourceId.parse("citymustgrow:travelling_merchant"));
        }
    }

    @Test
    void every_traveller_and_their_lines_are_in_both_languages() throws Exception {
        for (var language : List.of("en_us", "pt_pt")) {
            var text = Files.readString(LANG.resolve(language + ".json"));
            for (var id : List.of("bard", "bookseller", "travelling_merchant")) {
                assertThat(text).as(language).contains("\"" + VisitorFiles.nameKey(ResourceId.of("citymustgrow", id)) + "\"");
            }
            for (var kind : Visitor.Kind.values()) {
                for (int way = 1; way <= Travellers.WAYS; way++) {
                    assertThat(text).as(language).contains("\"citymustgrow.tavern.talk." + kind.key() + ".greeting." + way + "\"");
                }
            }
            for (int way = 1; way <= Travellers.WAYS; way++) {
                assertThat(text).as(language).contains("\"citymustgrow.tavern.talk.bard.news." + way + "\"");
            }
            assertThat(text).as(language).contains("\"citymustgrow.tavern.talk.bard.no_news\"", "\"citymustgrow.tavern.talk.merchant.leaves\"",
                    "\"citymustgrow.tavern.talk.bookseller.books\"", "\"citymustgrow.tavern.goods\"", "\"citymustgrow.tavern.song\"");
        }
    }

    @Test
    void a_visitor_the_rules_refuse_is_reported_and_left_out() throws IOException {
        var problems = new ArrayList<String>();
        var good = new VisitorFiles.Spec("bard", ResourceId.parse("citymustgrow:bard"), 8, 50, new VisitorFiles.Stay(1, 3));
        var longer = new VisitorFiles.Spec("bard", ResourceId.parse("citymustgrow:bard"), 2, 50, new VisitorFiles.Stay(1, 3));
        var unknown = new VisitorFiles.Spec("juggler", ResourceId.parse("citymustgrow:bard"), 8, 50, new VisitorFiles.Stay(1, 3));
        var loaded = VisitorFiles.assemble(Map.of(Identifier.fromNamespaceAndPath("citymustgrow", "bard"), good,
                Identifier.fromNamespaceAndPath("citymustgrow", "long"), longer,
                Identifier.fromNamespaceAndPath("citymustgrow", "juggler"), unknown), problems::add);
        assertThat(loaded).containsOnlyKeys(ResourceId.parse("citymustgrow:bard"));
        assertThat(problems).hasSize(2);
        assertThat(VisitorFiles.wares(ResourceId.parse("citymustgrow:bookseller"))).isEqualTo(ResourceId.parse("citymustgrow:visitor/bookseller"));
    }
}
