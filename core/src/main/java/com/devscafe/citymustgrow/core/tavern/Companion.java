package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.progression.Skill;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One of the world's named companions (decision tavernas-e-mercenarios §5), as Mount &amp; Blade's
 * heroes met in taverns: someone with a name, a land, a story told in a few lines, what they are
 * good at, their ways, what they ask to join and what they are paid, and whom of the others they
 * like and cannot stand. Each lives once in a world: one player at a time has them.
 * {@code data/<ns>/citymustgrow/companion/<id>.json}; their words are lang lines
 * ({@code citymustgrow.companion.<id>.origin}, {@code .story.<1..story>}).
 *
 * @param id       their file's name ({@code borcha}), the key of their words
 * @param name     their name, the same in every language
 * @param culture  the culture they come from ({@code citymustgrow:taiga})
 * @param woman    a woman (else a man): how the screens draw them
 * @param troop    the troop whose kit they wear and fight with
 * @param story    how many lines their story has
 * @param skills   what they are good at, by the player's skills, 0..20
 * @param traits   their ways ({@code honourable}, {@code greedy}): words for the screens
 * @param price    the emeralds they ask to join
 * @param wage     what they are paid each day
 * @param minLevel the main level a player must have before they follow them
 * @param likes    companions they get on with
 * @param dislikes companions they will not ride with
 */
public record Companion(String id, String name, ResourceId culture, boolean woman, ResourceId troop, int story,
                        Map<Skill, Integer> skills, List<String> traits, int price, int wage, int minLevel,
                        List<String> likes, List<String> dislikes) {

    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
    public static final int MAX_SKILL = 20;

    public Companion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(culture, "culture");
        Objects.requireNonNull(troop, "troop");
        if (!ID.matcher(id).matches() || name.isBlank()) {
            throw new IllegalArgumentException("not a companion's id and name: '" + id + "', '" + name + "'");
        }
        if (story < 1 || price < 0 || wage < 0 || minLevel < 1) {
            throw new IllegalArgumentException("not a companion: " + id + " story " + story + " price " + price + " wage " + wage
                    + " level " + minLevel);
        }
        var copy = new EnumMap<Skill, Integer>(Skill.class);
        skills.forEach((skill, level) -> {
            if (level < 0 || level > MAX_SKILL) {
                throw new IllegalArgumentException(id + "'s " + skill + " is 0.." + MAX_SKILL + ": " + level);
            }
            copy.put(skill, level);
        });
        skills = java.util.Collections.unmodifiableMap(copy);
        traits = List.copyOf(traits);
        likes = List.copyOf(likes);
        dislikes = List.copyOf(dislikes);
        if (likes.contains(id) || dislikes.contains(id)) {
            throw new IllegalArgumentException(id + " has an opinion of themselves");
        }
    }

    /** Their level in {@code skill}; 0 for one they never learned. */
    public int skill(Skill skill) {
        return skills.getOrDefault(skill, 0);
    }
}
