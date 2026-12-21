package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, asked from the book at a village board ({@link CensusRequest}): the village's
 * people, one by one, and how housed, fed and employed they are (decision
 * villagers-oficios-e-governacao §5). Ids, not text. Read-only; the client may point a person out
 * in the world, it does not command them.
 *
 * @param village  the village's name
 * @param beds     beds in the village; {@code foodDays} days its food lasts its people
 * @param jobSites job sites (vanilla workstations and trading desks) on its land, loaded;
 *                 {@code employed} villagers there with a profession
 * @param people   the living, by name; at most {@code 256}
 * @param anchor   where it was asked from: the screen closes when the player walks away
 */
public record CensusPanel(String village, int beds, int foodDays, int jobSites, int employed, List<Person> people,
                          MarketOffer.Anchor anchor) implements CustomPacketPayload {

    /**
     * One of the village's people.
     *
     * @param entity    the body's entity id, {@code -1} when it is not loaded (then only the census is known)
     * @param name      the census name
     * @param job       the vanilla profession ({@code minecraft:farmer}) or, for one serving, the
     *                  office ({@code citymustgrow:guard}); empty for none
     * @param serving   whether they serve an office (an actor)
     * @param level     the vanilla profession level, 1 to 5; 0 for none or one serving
     * @param child     whether a child
     * @param activity  what they are at ({@code work}, {@code rest}, {@code serve}...), empty when not loaded
     * @param home      whether they have a bed of their own
     * @param health    health in percent, 100 when not loaded
     * @param face      their face, as they look in the world
     * @param gear      what they wear and ride, to show them whole when their body is not loaded
     */
    public record Person(int entity, String name, String job, boolean serving, int level, boolean child, String activity,
                         boolean home, int health, Face face, Gear gear) {

        static final StreamCodec<FriendlyByteBuf, Person> CODEC = StreamCodec.of(
                (buffer, person) -> {
                    buffer.writeVarInt(person.entity());
                    buffer.writeUtf(person.name(), Wire.MAX_STRING);
                    buffer.writeUtf(person.job(), Wire.MAX_STRING);
                    buffer.writeBoolean(person.serving());
                    buffer.writeVarInt(person.level());
                    buffer.writeBoolean(person.child());
                    buffer.writeUtf(person.activity(), Wire.MAX_STRING);
                    buffer.writeBoolean(person.home());
                    buffer.writeVarInt(person.health());
                    Face.CODEC.encode(buffer, person.face());
                    Gear.CODEC.encode(buffer, person.gear());
                },
                buffer -> new Person(buffer.readVarInt(), Wire.readString(buffer), Wire.readString(buffer), buffer.readBoolean(),
                        buffer.readVarInt(), buffer.readBoolean(), Wire.readString(buffer), buffer.readBoolean(),
                        buffer.readVarInt(), Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer)));

        public Person {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(job, "job");
            Objects.requireNonNull(activity, "activity");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
        }

        /** One whose gear is not told. */
        public Person(int entity, String name, String job, boolean serving, int level, boolean child, String activity,
                      boolean home, int health, Face face) {
            this(entity, name, job, serving, level, child, activity, home, health, face, Gear.NONE);
        }

        /** The same person wearing and riding {@code worn}. */
        public Person withGear(Gear worn) {
            return new Person(entity, name, job, serving, level, child, activity, home, health, face, worn);
        }

        /** One with no face to draw. */
        public Person(int entity, String name, String job, boolean serving, int level, boolean child, String activity,
                      boolean home, int health) {
            this(entity, name, job, serving, level, child, activity, home, health, Face.NONE);
        }

        /** Whether the body is loaded, so the client can point it out. */
        public boolean loaded() {
            return entity >= 0;
        }

        /** Whether hurt: below full health. */
        public boolean hurt() {
            return health < 100;
        }
    }

    public static final Type<CensusPanel> TYPE = new Type<>(ProtocolVersion.channel("census_panel"));

    public static final StreamCodec<FriendlyByteBuf, CensusPanel> CODEC = StreamCodec.of(
            (buffer, panel) -> {
                buffer.writeUtf(panel.village(), Wire.MAX_STRING);
                buffer.writeVarInt(panel.beds());
                buffer.writeVarInt(panel.foodDays());
                buffer.writeVarInt(panel.jobSites());
                buffer.writeVarInt(panel.employed());
                Wire.writeList(buffer, panel.people(), Person.CODEC);
                MarketOffer.Anchor.CODEC.encode(buffer, panel.anchor());
            },
            buffer -> new CensusPanel(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), Wire.readList(buffer, Person.CODEC), MarketOffer.Anchor.CODEC.decode(buffer)));

    public CensusPanel {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(anchor, "anchor");
        people = List.copyOf(people);
    }

    /** Beds no one has yet. */
    public int freeBeds() {
        return Math.max(0, beds - people.size());
    }

    @Override
    public Type<CensusPanel> type() {
        return TYPE;
    }
}
