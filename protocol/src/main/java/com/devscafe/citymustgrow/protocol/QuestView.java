package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * A mission as a screen shows it (decision missoes §6): offered (on a card or the village board),
 * being done, or finished (in the journal). Words as {@link Spoken} lines, worded by the client.
 *
 * @param id      the mission's id; 0 for an offer
 * @param origin  the problem it is about: what an offer is taken by
 * @param title   its title
 * @param pitch   what the giver said of it
 * @param village the village it is of
 * @param giver   who asks
 * @param steps   who to talk to, and whether done
 * @param choices how it may end: offered once it is ripe, to whoever has it open at the giver
 * @param days    the days left to settle it (for an offer, the days it gives)
 * @param state   where it stands
 * @param outcome how it ended (a choice's label); empty until then
 */
public record QuestView(long id, String origin, Spoken title, Spoken pitch, String village, String giver, List<Step> steps,
                        List<Choice> choices, int days, State state, Spoken outcome) {

    public enum State { OFFERED, ACTIVE, DONE, FAILED }

    /** Someone to talk to: what to do, whether done, whether needed to settle it, whether it is the one on the card. */
    public record Step(Spoken hint, boolean done, boolean required, boolean here) {

        static final StreamCodec<FriendlyByteBuf, Step> CODEC = StreamCodec.of(
                (buffer, step) -> {
                    Spoken.CODEC.encode(buffer, step.hint());
                    buffer.writeBoolean(step.done());
                    buffer.writeBoolean(step.required());
                    buffer.writeBoolean(step.here());
                },
                buffer -> new Step(Spoken.CODEC.decode(buffer), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean()));

        public Step {
            Objects.requireNonNull(hint, "hint");
        }
    }

    /** One way to end it. */
    public record Choice(String key, Spoken label) {

        static final StreamCodec<FriendlyByteBuf, Choice> CODEC = StreamCodec.of(
                (buffer, choice) -> {
                    buffer.writeUtf(choice.key(), Wire.MAX_STRING);
                    Spoken.CODEC.encode(buffer, choice.label());
                },
                buffer -> new Choice(Wire.readString(buffer), Spoken.CODEC.decode(buffer)));

        public Choice {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    /** Nothing said. */
    public static final Spoken NOTHING = new Spoken("", "", List.of());

    public static final StreamCodec<FriendlyByteBuf, QuestView> CODEC = StreamCodec.of(
            (buffer, quest) -> {
                buffer.writeVarLong(quest.id());
                buffer.writeUtf(quest.origin(), Wire.MAX_STRING);
                Spoken.CODEC.encode(buffer, quest.title());
                Spoken.CODEC.encode(buffer, quest.pitch());
                buffer.writeUtf(quest.village(), Wire.MAX_STRING);
                buffer.writeUtf(quest.giver(), Wire.MAX_STRING);
                Wire.writeList(buffer, quest.steps(), Step.CODEC);
                Wire.writeList(buffer, quest.choices(), Choice.CODEC);
                buffer.writeVarInt(quest.days());
                buffer.writeVarInt(quest.state().ordinal());
                Spoken.CODEC.encode(buffer, quest.outcome());
            },
            buffer -> {
                long id = buffer.readVarLong();
                String origin = Wire.readString(buffer);
                var title = Spoken.CODEC.decode(buffer);
                var pitch = Spoken.CODEC.decode(buffer);
                String village = Wire.readString(buffer);
                String giver = Wire.readString(buffer);
                var steps = Wire.readList(buffer, Step.CODEC);
                var choices = Wire.readList(buffer, Choice.CODEC);
                int days = buffer.readVarInt();
                int state = buffer.readVarInt();
                if (state < 0 || state >= State.values().length) {
                    throw new IllegalArgumentException("no such state: " + state);
                }
                return new QuestView(id, origin, title, pitch, village, giver, steps, choices, days, State.values()[state],
                        Spoken.CODEC.decode(buffer));
            });

    public QuestView {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(pitch, "pitch");
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(giver, "giver");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(outcome, "outcome");
        steps = List.copyOf(steps);
        choices = List.copyOf(choices);
    }

    /** Whether a step waits on the person whose card it is on. */
    public boolean asksHere() {
        return steps.stream().anyMatch(step -> step.here() && !step.done());
    }
}
