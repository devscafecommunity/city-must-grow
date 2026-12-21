package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A mission a village offers: of which source, the problem it is about ({@code origin}, one mission
 * at a time for each), who plays which part ({@code roles}: the {@link #GIVER} asks) and the twist the
 * source drew for it; the {@code places} it sends the player to, by name (decision missoes §11).
 */
public record QuestOffer(String source, VillageId village, String origin, Map<String, InhabitantId> roles, String twist,
                         Map<String, Place> places) {

    /** The role of whoever asks the player: the mission is taken from them and settled with them. */
    public static final String GIVER = "giver";

    public QuestOffer {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(twist, "twist");
        roles = Collections.unmodifiableMap(new LinkedHashMap<>(roles));
        places = Collections.unmodifiableMap(new TreeMap<>(places));
        if (!roles.containsKey(GIVER)) {
            throw new IllegalArgumentException("a mission is asked by someone: " + origin);
        }
    }

    /** A mission about people only. */
    public QuestOffer(String source, VillageId village, String origin, Map<String, InhabitantId> roles, String twist) {
        this(source, village, origin, roles, twist, Map.of());
    }

    public InhabitantId giver() {
        return roles.get(GIVER);
    }

    /** Whether {@code person} plays a part in it. */
    public boolean involves(InhabitantId person) {
        return roles.containsValue(person);
    }
}
