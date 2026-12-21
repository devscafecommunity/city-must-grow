package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

/**
 * The travellers who visit taverns, from data packs («taberna viva»):
 * {@code data/<ns>/citymustgrow/visitor/<id>.json}, the file's id theirs:
 * <pre>{@code
 * {"kind": "bard", "persona": "citymustgrow:bard", "every": 8, "chance": 60, "stay": {"min": 1, "max": 3}}
 * }</pre>
 * {@code kind} is {@code bard}, {@code bookseller} or {@code merchant}. What they sell is their
 * offers file ({@code citymustgrow/offers/visitor/<id>.json}, the trades' own format). Their name is
 * the lang line {@code citymustgrow.visitor.<id>}. A file that does not parse is logged and skipped by
 * vanilla; one the rules refuse is logged and skipped here.
 */
public final class VisitorFiles {

    public static final FileToIdConverter VISITORS = FileToIdConverter.json("citymustgrow/visitor");

    /** How long they stay. */
    record Stay(int min, int max) {
    }

    /** A visitor's file before it gets its id. */
    record Spec(String kind, ResourceId persona, int every, int chance, Stay stay) {

        Visitor withId(ResourceId id) {
            return new Visitor(id, Visitor.Kind.valueOf(kind.toUpperCase(Locale.ROOT)), persona, every, chance, stay.min(), stay.max());
        }
    }

    static final Codec<Stay> STAY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("min").forGetter(Stay::min),
            Codec.INT.fieldOf("max").forGetter(Stay::max)
    ).apply(instance, Stay::new));

    static final Codec<Spec> SPEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("kind").forGetter(Spec::kind),
            VillageCodecs.RESOURCE_ID.fieldOf("persona").forGetter(Spec::persona),
            Codec.INT.fieldOf("every").forGetter(Spec::every),
            Codec.INT.fieldOf("chance").forGetter(Spec::chance),
            STAY.fieldOf("stay").forGetter(Spec::stay)
    ).apply(instance, Spec::new));

    private VisitorFiles() {
    }

    /** Every visitor the data packs give, by id. */
    public static Map<ResourceId, Visitor> load(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, Spec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, VISITORS, JsonOps.INSTANCE, SPEC, files);
        return assemble(files, problems);
    }

    static Map<ResourceId, Visitor> assemble(Map<Identifier, Spec> files, Consumer<String> problems) {
        var visitors = new TreeMap<ResourceId, Visitor>();
        new TreeMap<>(files).forEach((file, spec) -> {
            var id = ResourceId.of(file.getNamespace(), file.getPath());
            try {
                visitors.put(id, spec.withId(id));
            } catch (IllegalArgumentException refused) {
                problems.accept("visitor " + file + ": " + refused.getMessage());
            }
        });
        return visitors;
    }

    /** The lang key of a visitor's name. */
    public static String nameKey(ResourceId visitor) {
        return "citymustgrow.visitor." + visitor.path();
    }

    /** The id of a visitor's offers ({@code citymustgrow/offers/visitor/<id>.json}). */
    public static ResourceId wares(ResourceId visitor) {
        return ResourceId.of(visitor.namespace(), "visitor/" + visitor.path());
    }
}
