package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.social.Line;
import java.util.List;
import java.util.Objects;

/**
 * How a mission goes, as its source makes it of an offer: the title and the giver's words, the
 * people to talk to (each a {@link Step}, in any order) and how it may end (each a {@link Choice},
 * open once every required step is done, settled with the giver).
 */
public record QuestPlan(Line title, Line pitch, List<Step> steps, List<Choice> choices, int days) {

    public QuestPlan {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(pitch, "pitch");
        steps = List.copyOf(steps);
        choices = List.copyOf(choices);
        if (choices.isEmpty() || days <= 0) {
            throw new IllegalArgumentException("a mission ends some way, within some days");
        }
    }

    /** Someone to talk to: what the player is told to do, and what they say when asked. */
    public record Step(String role, Line hint, Line said, boolean required) {
        public Step {
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(hint, "hint");
            Objects.requireNonNull(said, "said");
        }
    }

    /** One way it may end, what the giver says to it, and what it does. */
    public record Choice(String key, Line label, Line reply, List<Effect> effects) {
        public Choice {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(reply, "reply");
            effects = List.copyOf(effects);
        }
    }
}
