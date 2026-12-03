package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;

/** The JSON shipped in the mod loads cleanly through vanilla and matches the reference content. */
class ShippedContentTest {

    private static WorldContent loadShipped(List<String> problems) throws URISyntaxException {
        var anyFile = ShippedContentTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            return ContentLoader.load(resources, 2, problems::add);
        }
    }

    @Test
    void loads_without_problems() throws URISyntaxException {
        var problems = new ArrayList<String>();

        loadShipped(problems);

        assertThat(problems).isEmpty();
    }

    @Test
    void economy_matches_the_reference_economy() throws URISyntaxException {
        var economy = loadShipped(new ArrayList<>()).economy();
        var reference = DefaultEconomy.create();

        assertThat(economy.jobs()).containsExactlyInAnyOrderElementsOf(reference.jobs().stream()
                .map(job -> new JobDefinition(job.job(), job.weight(),
                        job.yields().stream().sorted(Comparator.comparing(Yield::resource)).toList()))
                .toList());
        assertThat(economy.diet().nutrition()).isEqualTo(reference.diet().nutrition());
    }

    @Test
    void rules_match_the_reference_rules() throws URISyntaxException {
        assertThat(loadShipped(new ArrayList<>()).rules().rules()).isEqualTo(DefaultRules.book().rules());
    }
}
