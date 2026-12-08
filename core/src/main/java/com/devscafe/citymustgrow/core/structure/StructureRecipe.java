package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * All it takes to raise a generated structure again, block for block: which generator and which
 * {@code version} of it, the size, the palette it was given and the seed. (Named so as not to be
 * taken for a crafting {@code Recipe}.)
 *
 * <p>A recipe is the id of its blueprint
 * ({@code citymustgrow:generated/house/v1/7x9/oak/00c0ffee00c0ffee}), so the works a village
 * records, its repairs and its saves keep it with no state of their own, as they keep a template's
 * id. A generator whose output changes takes a new version: what stands was built by the old one.
 */
public record StructureRecipe(String type, int version, int width, int depth, String palette, long seed) {

    /** The first part of a generated blueprint's path. */
    public static final String MARK = "generated";

    private static final Pattern WORD = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern SIZE = Pattern.compile("(\\d{1,3})x(\\d{1,3})");
    private static final Pattern SEED = Pattern.compile("[0-9a-f]{16}");
    private static final int PARTS = 6;

    public StructureRecipe {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(palette, "palette");
        if (!WORD.matcher(type).matches() || !WORD.matcher(palette).matches()) {
            throw new IllegalArgumentException("not a recipe's type and palette: '" + type + "', '" + palette + "'");
        }
        if (version <= 0 || width <= 0 || depth <= 0) {
            throw new IllegalArgumentException("not a recipe: v" + version + " " + width + "x" + depth);
        }
    }

    /** The id of the blueprint this recipe gives. */
    public ResourceId id() {
        return ResourceId.of(CityMustGrowApi.MOD_ID, String.join("/", MARK, type, "v" + version, width + "x" + depth,
                palette, String.format(Locale.ROOT, "%016x", seed)));
    }

    /** The recipe a blueprint id stands for; empty if it is not a generated one (or does not read). */
    public static Optional<StructureRecipe> read(ResourceId id) {
        var parts = id.path().split("/");
        if (!id.namespace().equals(CityMustGrowApi.MOD_ID) || parts.length != PARTS || !parts[0].equals(MARK)
                || !parts[2].startsWith("v")) {
            return Optional.empty();
        }
        var size = SIZE.matcher(parts[3]);
        if (!size.matches() || !SEED.matcher(parts[5]).matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new StructureRecipe(parts[1], Integer.parseInt(parts[2].substring(1)),
                    Integer.parseInt(size.group(1)), Integer.parseInt(size.group(2)), parts[4],
                    Long.parseUnsignedLong(parts[5], 16)));
        } catch (IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }
}
