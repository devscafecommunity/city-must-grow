package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.social.Conduct;
import java.util.Objects;

/** What settling a mission (or taking it, {@link QuestPlan#given}) does: the server applies each to the world. */
public sealed interface Effect {

    /** How the one playing {@code role} stands with the player moves by {@code delta}. */
    record Relation(String role, int delta) implements Effect {
        public Relation {
            Objects.requireNonNull(role, "role");
        }
    }

    /** What the player showed of themselves (honesty, mercy...). */
    record Shown(Conduct.Event event) implements Effect {
        public Shown {
            Objects.requireNonNull(event, "event");
        }
    }

    /** Emeralds from the village's treasury to the player, as many as it holds up to {@code count}. */
    record Emeralds(int count) implements Effect {
        public Emeralds {
            if (count <= 0) {
                throw new IllegalArgumentException("no emeralds to give: " + count);
            }
        }
    }

    /** The problem is gone for good: no mission is born of the same origin again. */
    record Settled() implements Effect {
    }

    /** The player practises: {@code units} of {@code practice} on their sheet (decision ficha-do-jogador). */
    record Practise(Practice practice, int units) implements Effect {
        public Practise {
            Objects.requireNonNull(practice, "practice");
            if (units <= 0) {
                throw new IllegalArgumentException("nothing practised: " + units);
            }
        }
    }

    /** The player is handed what the loot table {@code table} ({@code citymustgrow:quests/bounty}) rolls. */
    record Loot(String table) implements Effect {
        public Loot {
            Objects.requireNonNull(table, "table");
        }
    }

    /** {@code amount} of {@code resource} ({@code emerald}) go into the village's store. */
    record Stock(String resource, int amount) implements Effect {
        public Stock {
            Objects.requireNonNull(resource, "resource");
            if (amount <= 0) {
                throw new IllegalArgumentException("nothing stored: " + amount);
            }
        }
    }

    /** The village writes it in its chronicle, under {@code key} ({@code quest_hideout}). */
    record Chronicled(String key) implements Effect {
        public Chronicled {
            Objects.requireNonNull(key, "key");
        }
    }

    /** The player is handed the mission's sealed letter, for the people of the place named {@code place}. */
    record Letter(String place) implements Effect {
        public Letter {
            Objects.requireNonNull(place, "place");
        }
    }
}
