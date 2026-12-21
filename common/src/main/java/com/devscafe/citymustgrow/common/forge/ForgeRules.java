package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

/**
 * The forge's rules from data packs: {@code data/citymustgrow/citymustgrow/forging/rules.json} (what
 * a unit of metal and a blow are worth, parts said outright under {@code parts}, which items are
 * which metal under {@code metals}, the grindstone's sweet spot). A pack that ships the file
 * replaces the mod's; a side that was given no data pack reads the mod's own.
 */
public final class ForgeRules {

    public static final Identifier FILE = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "citymustgrow/forging/rules.json");
    private static final String SHIPPED = "/data/" + CityMustGrowApi.MOD_ID + "/citymustgrow/forging/rules.json";

    private static final Codec<Forging.Need> NEED = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1, 64).fieldOf("blows").forGetter(Forging.Need::blows),
            Codec.intRange(1, 16).fieldOf("metal").forGetter(Forging.Need::metal)
    ).apply(instance, Forging.Need::new));

    public static final Codec<Forging> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1, 100_000).fieldOf("grams_per_unit").forGetter(Forging::gramsPerUnit),
            Codec.intRange(1, 100_000).fieldOf("grams_per_blow").forGetter(Forging::gramsPerBlow),
            Codec.intRange(1, 64).fieldOf("min_blows").forGetter(Forging::minBlows),
            Codec.intRange(1, 64).fieldOf("max_blows").forGetter(Forging::maxBlows),
            Codec.unboundedMap(Codec.STRING, NEED).optionalFieldOf("parts", Map.of()).forGetter(Forging::overrides),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("metals").forGetter(Forging::metals),
            Codec.intRange(1, 1000).fieldOf("grind_sweet_from").forGetter(Forging::grindSweetFrom),
            Codec.intRange(1, 1000).fieldOf("grind_sweet_to").forGetter(Forging::grindSweetTo)
    ).apply(instance, Forging::new));

    private static volatile Forging loaded;
    private static volatile Forging shipped;

    private ForgeRules() {
    }

    public static Forging current() {
        var now = loaded;
        return now != null ? now : shipped();
    }

    /** Reads the rules of the data packs (the weapons' reload listener calls it). */
    public static void load(ResourceManager resources) {
        var file = resources.getResource(FILE);
        if (file.isEmpty()) {
            loaded = null;
            return;
        }
        try (Reader reader = file.get().openAsReader()) {
            loaded = parse(reader).orElse(null);
        } catch (IOException | RuntimeException failed) {
            CityMustGrow.LOG.warn("City Must Grow forge: could not read {}: {}", FILE, failed.toString());
            loaded = null;
        }
    }

    /** The mod's own rules file. */
    public static Forging shipped() {
        var known = shipped;
        if (known != null) {
            return known;
        }
        Forging read = Forging.DEFAULTS;
        try (var stream = ForgeRules.class.getResourceAsStream(SHIPPED)) {
            if (stream != null) {
                read = parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).orElse(Forging.DEFAULTS);
            }
        } catch (IOException | RuntimeException failed) {
            CityMustGrow.LOG.warn("City Must Grow forge: could not read the mod's own rules: {}", failed.toString());
        }
        shipped = read;
        return read;
    }

    public static Optional<Forging> parse(Reader reader) {
        return CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).result();
    }
}
