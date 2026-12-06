package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * How one village dresses the templates it builds (R2.13): its {@link Style} (or {@link #NO_STYLE})
 * and its colour, one of the sixteen dyes, for its beds, wool, carpets and banners.
 *
 * <p>A dressed template is known by an id of its own, the template's with the look after
 * {@link #MARK} ({@code minecraft:village/plains/houses/plains_small_house_1/_look/citymustgrow/jungle/red}),
 * so works, repairs and saves keep it with no extra state. Every choice is deterministic: by the
 * village for its colour, by the block's place in the template for the style's random blocks.
 */
public record Look(ResourceId style, String colour) {

    public static final String MARK = "/_look/";
    public static final ResourceId NO_STYLE = ResourceId.of("citymustgrow", "none");
    /** In vanilla's order (dye ids). */
    public static final List<String> COLOURS = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime",
            "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    private static final Pattern COLOURED = Pattern.compile(
            "(" + String.join("|", COLOURS) + ")_(bed|wool|carpet|banner|wall_banner)");

    public Look {
        Objects.requireNonNull(style, "style");
        if (!COLOURS.contains(colour)) {
            throw new IllegalArgumentException("not a dye colour: " + colour);
        }
    }

    /** The village's colour: the same for all its life. */
    public static String colourOf(Village village) {
        var id = village.id().value();
        return COLOURS.get(Math.floorMod(mix(id.getMostSignificantBits() ^ id.getLeastSignificantBits()), COLOURS.size()));
    }

    /** The look of {@code village} with {@code style} (the one of its landscape, if any). */
    public static Look of(Village village, Optional<Style> style) {
        return new Look(style.map(Style::id).orElse(NO_STYLE), colourOf(village));
    }

    /** The id of {@code template} dressed in this look (an id already dressed is dressed anew, not twice). */
    public ResourceId on(ResourceId id) {
        var template = template(id);
        return ResourceId.of(template.namespace(), template.path() + MARK + style.namespace() + "/" + style.path()
                + "/" + colour);
    }

    /** The template under a dressed id; the id itself if it is not dressed. */
    public static ResourceId template(ResourceId id) {
        int mark = id.path().indexOf(MARK);
        return mark < 0 ? id : ResourceId.of(id.namespace(), id.path().substring(0, mark));
    }

    /** The look of a dressed id; empty if it is a plain template (or its look does not read). */
    public static Optional<Look> read(ResourceId id) {
        int mark = id.path().indexOf(MARK);
        if (mark < 0) {
            return Optional.empty();
        }
        var parts = id.path().substring(mark + MARK.length()).split("/");
        if (parts.length < 3) {
            return Optional.empty();
        }
        try {
            var style = ResourceId.of(parts[0], String.join("/", List.of(parts).subList(1, parts.length - 1)));
            return Optional.of(new Look(style, parts[parts.length - 1]));
        } catch (IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * The block this look puts where the template has {@code block}, at {@code (x, y, z)} of the
     * template: the style's block, in the village's colour.
     */
    public ResourceId dress(ResourceId block, int x, int y, int z, Optional<Style> style) {
        var styled = style.map(found -> found.block(block, noise(x, y, z, colour.hashCode()))).orElse(block);
        if (!styled.namespace().equals("minecraft")) {
            return styled;
        }
        var matcher = COLOURED.matcher(styled.path());
        return matcher.matches() ? ResourceId.of("minecraft", colour + "_" + matcher.group(2)) : styled;
    }

    /** A well-spread number for a place and a salt. */
    public static long noise(int x, int y, int z, long salt) {
        return mix(((long) x * 73_856_093L) ^ ((long) y * 19_349_663L) ^ ((long) z * 83_492_791L) ^ salt);
    }

    /** SplitMix64's finaliser: spreads close inputs far apart. */
    static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
