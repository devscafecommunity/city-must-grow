package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.apprentice.Chapter;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.Scales;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

/**
 * The crafts' paths from data packs: {@code data/<namespace>/citymustgrow/apprenticeship/<craft>.json},
 * the craft's id being the file's name. A goal's thresholds may be written as names on a ladder
 * ({@code "quality": "balanced"}, {@code "metal": "steel"}; {@link Scales}) or as plain numbers. A side
 * that was given no data pack reads the mod's own paths.
 */
public final class Crafts {

    public static final FileToIdConverter FILES = FileToIdConverter.json("citymustgrow/apprenticeship");
    /** The paths the mod ships, by id. */
    public static final List<String> SHIPPED = List.of("smith");

    private static final Codec<Map<String, Integer>> BOUNDS = Codec.unboundedMap(Codec.STRING, Codec.either(Codec.INT, Codec.STRING))
            .comapFlatMap(Crafts::places, Crafts::named);

    public static final Codec<Goal> GOAL = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Goal::id),
            Codec.STRING.fieldOf("event").forGetter(Goal::event),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("is", Map.of()).forGetter(Goal::is),
            BOUNDS.optionalFieldOf("min", Map.of()).forGetter(Goal::min),
            BOUNDS.optionalFieldOf("max", Map.of()).forGetter(Goal::max),
            Codec.intRange(1, 10_000).optionalFieldOf("count", 1).forGetter(Goal::count),
            Codec.BOOL.optionalFieldOf("ordered", false).forGetter(Goal::ordered)
    ).apply(instance, Goal::new));

    private static final Codec<Chapter.Reward> REWARD = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 10_000).optionalFieldOf("emeralds", 0).forGetter(Chapter.Reward::emeralds),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 64)).optionalFieldOf("items", Map.of()).forGetter(Chapter.Reward::items),
            Codec.INT.optionalFieldOf("standing", 0).forGetter(Chapter.Reward::standing)
    ).apply(instance, Chapter.Reward::new));

    private static final Codec<Chapter.Option> OPTION = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Chapter.Option::id),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("conduct", Map.of()).forGetter(Chapter.Option::conduct),
            Codec.INT.optionalFieldOf("emeralds", 0).forGetter(Chapter.Option::emeralds),
            Codec.INT.optionalFieldOf("standing", 0).forGetter(Chapter.Option::standing)
    ).apply(instance, Chapter.Option::new));

    private static final Codec<Rank> RANK = Codec.STRING.comapFlatMap(key -> Rank.of(key) == Rank.NONE && !key.equals("none")
            ? DataResult.error(() -> "no such rank: " + key) : DataResult.success(Rank.of(key)), Rank::key);

    public static final Codec<Chapter> CHAPTER = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(Chapter::id),
            GOAL.listOf().fieldOf("goals").forGetter(Chapter::goals),
            GOAL.listOf().optionalFieldOf("otherwise", List.of()).forGetter(Chapter::otherwise),
            Codec.STRING.optionalFieldOf("needs", "").forGetter(Chapter::needs),
            GOAL.listOf().optionalFieldOf("remarks", List.of()).forGetter(Chapter::remarks),
            OPTION.listOf().optionalFieldOf("choice").forGetter(chapter -> chapter.choice().map(Chapter.Choice::options)),
            REWARD.optionalFieldOf("reward", Chapter.Reward.NONE).forGetter(Chapter::reward),
            RANK.optionalFieldOf("grants", Rank.NONE).forGetter(Chapter::grants),
            Codec.intRange(0, 10_000).optionalFieldOf("days", 0).forGetter(Chapter::days),
            Codec.STRING.optionalFieldOf("guide", "").forGetter(Chapter::guide)
    ).apply(instance, (id, goals, otherwise, needs, remarks, choice, reward, grants, days, guide) -> new Chapter(id, goals,
            otherwise, needs, remarks, choice.map(Chapter.Choice::new), reward, grants, days, guide)));

    /** A craft still without its id: the file's name gives it. */
    public static final Codec<Function<String, Craft>> CRAFT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("profession").forGetter(made -> made.apply("").profession()),
            Codec.STRING.optionalFieldOf("book", "").forGetter(made -> made.apply("").book()),
            CHAPTER.listOf().fieldOf("chapters").forGetter(made -> made.apply("").chapters()),
            Codec.INT.optionalFieldOf("min_standing", 0).forGetter(made -> made.apply("").minStanding()),
            Codec.intRange(0, 10_000).optionalFieldOf("abandon_days", 3).forGetter(made -> made.apply("").abandonDays()),
            Codec.intRange(0, 10_000).optionalFieldOf("abandon_standing", 0).forGetter(made -> made.apply("").abandonStanding())
    ).apply(instance, (profession, book, chapters, standing, days, cost) -> id -> new Craft(id.isEmpty() ? "craft" : id,
            profession, book, chapters, standing, days, cost)));

    private static volatile Map<String, Craft> loaded;
    private static volatile Map<String, Craft> shipped;

    private Crafts() {
    }

    private static DataResult<Map<String, Integer>> places(Map<String, Either<Integer, String>> written) {
        var places = new TreeMap<String, Integer>();
        for (var each : written.entrySet()) {
            var number = each.getValue().left();
            if (number.isPresent()) {
                places.put(each.getKey(), number.get());
                continue;
            }
            String name = each.getValue().right().orElse("");
            var place = Scales.place(each.getKey(), name);
            if (place.isEmpty()) {
                return DataResult.error(() -> "no " + each.getKey() + " named " + name);
            }
            places.put(each.getKey(), place.getAsInt());
        }
        return DataResult.success(places);
    }

    private static Map<String, Either<Integer, String>> named(Map<String, Integer> places) {
        var written = new TreeMap<String, Either<Integer, String>>();
        places.forEach((number, place) -> written.put(number, Scales.ladder(number).isEmpty()
                ? Either.left(place) : Either.right(Scales.name(number, place))));
        return written;
    }

    /** The paths in use: the data packs', or the mod's own. */
    public static Map<String, Craft> current() {
        var now = loaded;
        return now != null ? now : shipped();
    }

    public static Optional<Craft> craft(String id) {
        return Optional.ofNullable(current().get(id));
    }

    /** The craft whose masters are of {@code profession} ({@code minecraft:weaponsmith}). */
    public static Optional<Craft> taughtBy(String profession) {
        return current().values().stream().filter(craft -> craft.profession().equals(profession)).findFirst();
    }

    /** Reads the paths of the data packs (the weapons' reload listener calls it). */
    public static void load(ResourceManager resources) {
        var read = new TreeMap<String, Craft>();
        FILES.listMatchingResources(resources).forEach((file, resource) -> {
            String path = FILES.fileToId(file).getPath();
            String id = path.substring(path.lastIndexOf('/') + 1);
            try (Reader reader = resource.openAsReader()) {
                parse(reader).ifPresentOrElse(made -> read.put(id, made.apply(id)),
                        () -> CityMustGrow.LOG.warn("City Must Grow apprenticeships: {} is not a path", file));
            } catch (IOException | RuntimeException failed) {
                CityMustGrow.LOG.warn("City Must Grow apprenticeships: could not read {}: {}", file, failed.toString());
            }
        });
        loaded = read.isEmpty() ? null : Collections.unmodifiableMap(read);
    }

    /** The mod's own paths. */
    public static Map<String, Craft> shipped() {
        var known = shipped;
        if (known != null) {
            return known;
        }
        var read = new TreeMap<String, Craft>();
        for (var id : SHIPPED) {
            String file = "/data/" + CityMustGrowApi.MOD_ID + "/citymustgrow/apprenticeship/" + id + ".json";
            try (var stream = Crafts.class.getResourceAsStream(file)) {
                if (stream != null) {
                    parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).ifPresent(made -> read.put(id, made.apply(id)));
                }
            } catch (IOException | RuntimeException failed) {
                CityMustGrow.LOG.warn("City Must Grow apprenticeships: could not read the mod's own {}: {}", id, failed.toString());
            }
        }
        shipped = Collections.unmodifiableMap(read);
        return shipped;
    }

    public static Optional<Function<String, Craft>> parse(Reader reader) {
        return CRAFT.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).result();
    }
}
