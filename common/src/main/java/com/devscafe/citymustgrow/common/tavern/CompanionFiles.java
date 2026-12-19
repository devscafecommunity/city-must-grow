package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.tavern.Companion;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

/**
 * The world's companions from data packs (decision tavernas-e-mercenarios §5):
 * {@code data/<ns>/citymustgrow/companion/<id>.json}, the file's name their id:
 * <pre>{@code
 * {"name": "Osk", "culture": "citymustgrow:taiga", "woman": false, "troop": "citymustgrow:troop/taiga/man_at_arms",
 *  "story": 3, "skills": {"combat": 10}, "traits": ["gruff"], "price": 60, "wage": 4, "min_level": 3,
 *  "likes": ["zarifa"], "dislikes": ["mirela"]}
 * }</pre>
 * Their words are lang lines ({@code citymustgrow.companion.<id>.origin}, {@code .story.<n>}). A file
 * that does not parse is logged and skipped by vanilla; one the rules refuse is logged and skipped here.
 */
public final class CompanionFiles {

    public static final FileToIdConverter COMPANIONS = FileToIdConverter.json("citymustgrow/companion");

    /** A companion's file before it gets its id. */
    record Spec(String name, ResourceId culture, boolean woman, ResourceId troop, int story, Map<String, Integer> skills,
                List<String> traits, int price, int wage, int minLevel, List<String> likes, List<String> dislikes) {

        Companion withId(String id) {
            var known = new EnumMap<Skill, Integer>(Skill.class);
            skills.forEach((key, level) -> known.put(Skill.valueOf(key.toUpperCase(Locale.ROOT)), level));
            return new Companion(id, name, culture, woman, troop, story, known, traits, price, wage, minLevel, likes, dislikes);
        }
    }

    static final Codec<Spec> SPEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(Spec::name),
            VillageCodecs.RESOURCE_ID.fieldOf("culture").forGetter(Spec::culture),
            Codec.BOOL.optionalFieldOf("woman", false).forGetter(Spec::woman),
            VillageCodecs.RESOURCE_ID.fieldOf("troop").forGetter(Spec::troop),
            Codec.INT.fieldOf("story").forGetter(Spec::story),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("skills", Map.of()).forGetter(Spec::skills),
            Codec.STRING.listOf().optionalFieldOf("traits", List.of()).forGetter(Spec::traits),
            Codec.INT.fieldOf("price").forGetter(Spec::price),
            Codec.INT.fieldOf("wage").forGetter(Spec::wage),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(Spec::minLevel),
            Codec.STRING.listOf().optionalFieldOf("likes", List.of()).forGetter(Spec::likes),
            Codec.STRING.listOf().optionalFieldOf("dislikes", List.of()).forGetter(Spec::dislikes)
    ).apply(instance, Spec::new));

    private CompanionFiles() {
    }

    /** Every companion the data packs give, by id. */
    public static Map<String, Companion> load(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, Spec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, COMPANIONS, JsonOps.INSTANCE, SPEC, files);
        return assemble(files, problems);
    }

    static Map<String, Companion> assemble(Map<Identifier, Spec> files, Consumer<String> problems) {
        var companions = new TreeMap<String, Companion>();
        new TreeMap<>(files).forEach((file, spec) -> {
            try {
                companions.put(file.getPath(), spec.withId(file.getPath()));
            } catch (IllegalArgumentException refused) {
                problems.accept("companion " + file + ": " + refused.getMessage());
            }
        });
        return companions;
    }
}
