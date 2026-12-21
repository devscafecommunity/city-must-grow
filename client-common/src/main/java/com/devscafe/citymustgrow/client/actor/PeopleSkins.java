package com.devscafe.citymustgrow.client.actor;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The skin each of the people wears (decision vida-social-e-gente-propria §4): the one drawn for
 * their outfit and look ({@code textures/entity/people/<outfit>_<look>.png}; a troop's
 * {@code people/troop/<culture>/<name>_<look>.png}, decision arvores-de-tropas §6; made by
 * {@code tools/skinsmith}, with relief on the outer layer); or, if a resource pack puts skins in
 * {@code textures/entity/people/custom/}, one of those for everyone, chosen by who they are. The
 * custom skins are looked up again every so often, so a pack turned on shows without a restart.
 */
public final class PeopleSkins {

    /** Where a resource pack puts the skins it wants the people to wear. */
    static final String CUSTOM = "textures/entity/people/custom";
    /** How often the custom skins are looked up again (milliseconds). */
    static final long LOOK_AGAIN_MS = 10_000;

    private static List<Identifier> custom = List.of();
    private static long lookedAt = Long.MIN_VALUE;

    private PeopleSkins() {
    }

    /** The skin of someone wearing {@code outfit}, who is {@code who}, of any sex. */
    public static Identifier of(String outfit, UUID who) {
        return of(outfit, who, ActorView.Sex.UNKNOWN);
    }

    /**
     * The skin of someone wearing {@code outfit}, who is {@code who}, drawn as {@code sex}: one of the
     * outfit's men or women (playtest 2026-12-19: a woman's name on a man's face).
     */
    public static Identifier of(String outfit, UUID who, ActorView.Sex sex) {
        var custom = custom();
        if (!custom.isEmpty()) {
            return custom.get(Math.floorMod(who.hashCode(), custom.size()));
        }
        if (ActorView.troop(outfit)) {
            var skin = generated(outfit, ActorView.look(who, sex, outfit));
            // A troop a data pack added without skins of its own wears the guard's.
            return drawn(skin) ? skin : generated(FALLBACK_TROOP, ActorView.look(who, sex, FALLBACK_TROOP));
        }
        return generated(outfit, ActorView.look(who, sex, outfit));
    }

    /** The skin of the face a screen draws. */
    public static Identifier of(com.devscafe.citymustgrow.protocol.Face face) {
        return of(face.outfit(), face.who(), face.sex());
    }

    /** Worn by a troop whose skins are not in any resource pack. */
    static final String FALLBACK_TROOP = "guard";

    /** The generated skin of {@code outfit}, look {@code look}: a troop's under {@code people/troop/<culture>/}. */
    static Identifier generated(String outfit, int look) {
        String worn = ActorView.OUTFITS.contains(outfit) || ActorView.troop(outfit) ? outfit : ActorView.DEFAULT_OUTFIT;
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "textures/entity/people/" + worn + "_" + look + ".png");
    }

    private static final java.util.Map<Identifier, Boolean> DRAWN = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether a resource pack has {@code skin} (asked once per skin). */
    private static boolean drawn(Identifier skin) {
        var minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return true;
        }
        return DRAWN.computeIfAbsent(skin, id -> minecraft.getResourceManager().getResource(id).isPresent());
    }

    private static synchronized List<Identifier> custom() {
        long now = System.currentTimeMillis();
        if (now - lookedAt >= LOOK_AGAIN_MS) {
            lookedAt = now;
            var minecraft = Minecraft.getInstance();
            custom = minecraft == null ? List.of() : minecraft.getResourceManager()
                    .listResources(CUSTOM, id -> id.getPath().endsWith(".png")).keySet().stream().sorted().toList();
        }
        return custom;
    }
}
