package com.devscafe.citymustgrow.common.weapon;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.weapon.Armoury;
import com.devscafe.citymustgrow.core.weapon.DamageKind;
import com.devscafe.citymustgrow.core.weapon.Family;
import com.devscafe.citymustgrow.core.weapon.Hold;
import com.devscafe.citymustgrow.core.weapon.Material;
import com.devscafe.citymustgrow.core.weapon.Part;
import com.devscafe.citymustgrow.core.weapon.Quality;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;

/**
 * What weapons are made of, from data packs (decision forja-e-armas, section 2):
 * {@code data/<ns>/citymustgrow/weapon_part/<slot>/<id>.json}, {@code weapon_family/<id>.json},
 * {@code weapon_material/<id>.json} and {@code weapon_quality/<id>.json}. An id is the file's name
 * (a pack that names a shipped file replaces it). Files that do not parse are reported and left out.
 *
 * <p>A stack carries everything it shows and does (attributes, name, lore), so a client needs none
 * of this to hold a weapon; it needs it only to list weapons (the creative tab), and for that a
 * side that was given no data pack reads the mod's own files ({@link #shipped()}).
 */
public final class Armouries {

    public static final FileToIdConverter PARTS = FileToIdConverter.json("citymustgrow/weapon_part");
    public static final FileToIdConverter FAMILIES = FileToIdConverter.json("citymustgrow/weapon_family");
    public static final FileToIdConverter MATERIALS = FileToIdConverter.json("citymustgrow/weapon_material");
    public static final FileToIdConverter QUALITIES = FileToIdConverter.json("citymustgrow/weapon_quality");

    private static <E extends Enum<E>> Codec<E> named(Class<E> type) {
        return Codec.STRING.comapFlatMap(name -> {
            try {
                return DataResult.success(Enum.valueOf(type, name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException unknown) {
                return DataResult.error(() -> "no " + type.getSimpleName() + " named " + name);
            }
        }, value -> value.name().toLowerCase(Locale.ROOT));
    }

    private static final Codec<Slot> SLOT = named(Slot.class);
    private static final Codec<Integer> TINT = Codec.STRING.comapFlatMap(text -> {
        try {
            return DataResult.success(Integer.parseInt(text.startsWith("#") ? text.substring(1) : text, 16));
        } catch (NumberFormatException notAColour) {
            return DataResult.error(() -> "not a colour: " + text);
        }
    }, colour -> String.format(Locale.ROOT, "#%06X", colour));

    /** A part's file; its id is the file's name. */
    public static final Codec<Function<String, Part>> PART = RecordCodecBuilder.create(instance -> instance.group(
            SLOT.fieldOf("slot").forGetter(made -> made.apply("").slot()),
            Codec.STRING.listOf().optionalFieldOf("families", List.of()).forGetter(made -> made.apply("").families()),
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(made -> made.apply("").tags()),
            Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(made -> made.apply("").requires()),
            Codec.intRange(1, 100_000).fieldOf("mass").forGetter(made -> made.apply("").massGrams()),
            Codec.intRange(1, 1_000).fieldOf("length").forGetter(made -> made.apply("").lengthCm()),
            named(DamageKind.class).optionalFieldOf("damage").forGetter(made -> made.apply("").damage()),
            Codec.doubleRange(0.1, 4).optionalFieldOf("damage_multiplier", 1.0).forGetter(made -> made.apply("").damageMultiplier()),
            Codec.doubleRange(0.1, 4).optionalFieldOf("speed_multiplier", 1.0).forGetter(made -> made.apply("").speedMultiplier())
    ).apply(instance, (slot, families, tags, requires, mass, length, damage, damageMultiplier, speedMultiplier) ->
            id -> new Part(id, slot, families, tags, requires, mass, length, damage, damageMultiplier, speedMultiplier)));

    public static final Codec<Function<String, Family>> FAMILY = RecordCodecBuilder.create(instance -> instance.group(
            SLOT.listOf().fieldOf("slots").forGetter(made -> made.apply("").slots()),
            named(Hold.class).fieldOf("hold").forGetter(made -> made.apply("").hold()),
            Codec.intRange(1, 100_000).fieldOf("min_mass").forGetter(made -> made.apply("").minMassGrams()),
            Codec.intRange(1, 100_000).fieldOf("max_mass").forGetter(made -> made.apply("").maxMassGrams()),
            Codec.doubleRange(0.5, 40).fieldOf("damage").forGetter(made -> made.apply("").damage()),
            Codec.doubleRange(0.1, 4).fieldOf("speed").forGetter(made -> made.apply("").speed()),
            Codec.intRange(1, 100_000).fieldOf("durability").forGetter(made -> made.apply("").durability()),
            Codec.DOUBLE.optionalFieldOf("balance", 0.0).forGetter(made -> made.apply("").balanceCm()),
            Codec.doubleRange(0, 1).optionalFieldOf("balance_penalty", 0.0).forGetter(made -> made.apply("").balancePenalty()),
            Codec.doubleRange(0, 1).optionalFieldOf("hand", 0.0).forGetter(made -> made.apply("").hand()),
            Codec.BOOL.optionalFieldOf("head_extends", true).forGetter(made -> made.apply("").headExtends()),
            Codec.STRING.fieldOf("frame").forGetter(made -> made.apply("").frame())
    ).apply(instance, (slots, hold, min, max, damage, speed, durability, balance, penalty, hand, extend, frame) ->
            id -> new Family(id, slots, hold, min, max, damage, speed, durability, balance, penalty, hand, extend, frame)));

    public static final Codec<Function<String, Material>> MATERIAL = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0.1, 4).fieldOf("hardness").forGetter(made -> made.apply("").hardness()),
            Codec.doubleRange(0.1, 4).fieldOf("mass").forGetter(made -> made.apply("").massFactor()),
            Codec.doubleRange(0.05, 10).fieldOf("durability").forGetter(made -> made.apply("").durability()),
            TINT.fieldOf("tint").forGetter(made -> made.apply("").tint())
    ).apply(instance, (hardness, mass, durability, tint) -> id -> new Material(id, hardness, mass, durability, tint)));

    public static final Codec<Function<String, Quality>> QUALITY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(0.1, 4).fieldOf("damage").forGetter(made -> made.apply("").damage()),
            Codec.doubleRange(0.1, 4).fieldOf("speed").forGetter(made -> made.apply("").speed()),
            Codec.doubleRange(0.05, 10).fieldOf("durability").forGetter(made -> made.apply("").durability())
    ).apply(instance, (damage, speed, durability) -> id -> new Quality(id, damage, speed, durability)));

    private static volatile Armoury loaded = Armoury.EMPTY;
    private static volatile Armoury shipped;

    private Armouries() {
    }

    /** What the data packs give; on a side that was given none, the mod's own. */
    public static Armoury current() {
        var now = loaded;
        return now.isEmpty() ? shipped() : now;
    }

    /** Replaces what is loaded (the reload listener, on the server thread). */
    public static void use(Armoury armoury) {
        loaded = armoury;
    }

    /** Reads every weapon file of the data packs. */
    public static Armoury load(ResourceManager resources, Consumer<String> problems) {
        return new Armoury(
                scan(resources, FAMILIES, FAMILY, problems),
                scan(resources, PARTS, PART, problems),
                scan(resources, MATERIALS, MATERIAL, problems),
                scan(resources, QUALITIES, QUALITY, problems));
    }

    private static <T> List<T> scan(ResourceManager resources, FileToIdConverter where, Codec<Function<String, T>> codec,
                                    Consumer<String> problems) {
        var files = new TreeMap<Identifier, Function<String, T>>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, where, JsonOps.INSTANCE, codec, files);
        var made = new ArrayList<T>();
        files.forEach((file, maker) -> {
            try {
                made.add(maker.apply(name(file.getPath())));
            } catch (IllegalArgumentException wrong) {
                problems.accept(file + ": " + wrong.getMessage());
            }
        });
        return made;
    }

    private static String name(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The mod's own weapon files, read straight from where the mod is (no data pack needed). */
    public static Armoury shipped() {
        var known = shipped;
        if (known != null) {
            return known;
        }
        Armoury read;
        try {
            read = readShipped();
        } catch (IOException | RuntimeException | java.net.URISyntaxException failed) {
            CityMustGrow.LOG.warn("City Must Grow weapons: could not read the mod's own files: {}", failed.toString());
            read = Armoury.EMPTY;
        }
        shipped = read;
        return read;
    }

    private static Armoury readShipped() throws IOException, java.net.URISyntaxException {
        var marker = Armouries.class.getResource("/data/" + CityMustGrowApi.MOD_ID + "/citymustgrow/weapon_family/arming_sword.json");
        if (marker == null) {
            return Armoury.EMPTY;
        }
        URI uri = marker.toURI();
        FileSystem opened = null;
        Path file;
        try {
            file = Path.of(uri);
        } catch (java.nio.file.FileSystemNotFoundException | IllegalArgumentException inAJar) {
            opened = FileSystems.newFileSystem(uri, Map.of());
            file = Path.of(uri);
        }
        try {
            var root = file.getParent().getParent();
            return new Armoury(
                    read(root.resolve("weapon_family"), FAMILY),
                    read(root.resolve("weapon_part"), PART),
                    read(root.resolve("weapon_material"), MATERIAL),
                    read(root.resolve("weapon_quality"), QUALITY));
        } finally {
            if (opened != null) {
                opened.close();
            }
        }
    }

    private static <T> List<T> read(Path directory, Codec<Function<String, T>> codec) throws IOException {
        var made = new ArrayList<T>();
        try (var walk = Files.walk(directory)) {
            for (var path : walk.filter(each -> each.getFileName().toString().endsWith(".json")).sorted().toList()) {
                var json = GsonHelper.parse(Files.readString(path));
                Optional<Function<String, T>> maker = codec.parse(JsonOps.INSTANCE, json).result();
                String file = path.getFileName().toString();
                maker.ifPresent(make -> made.add(make.apply(file.substring(0, file.length() - ".json".length()))));
            }
        }
        return made;
    }
}
