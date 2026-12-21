package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, when the player uses a strategist's table: the village's garrison (decision
 * villagers-oficios-e-governacao §5). Who defends it, with what, doing what; how many it may field;
 * what threatens it now and lately. Ids, not text. Read-only except for who the village may hire
 * outright for the player's own emeralds ({@link #recruits}, decision muralhas-e-guardas).
 *
 * @param village  the village's name
 * @param cap      the most guards it may field now; {@code population} its people
 * @param alarm    whether its alarm is sounding
 * @param guards   those in its defense (guards, archers, its spotter and cleric) and the guards lent to it
 * @param golems   iron golems on its land
 * @param threats  the hostiles it knows of now, by entity type id
 * @param lately   what threatened it these last days
 * @param anchor   where the table is: the screen closes when the player walks away
 * @param recruits the troops the player may hire outright with emeralds ({@link GarrisonHire}), each at its own price
 */
public record GarrisonPanel(String village, int cap, int population, boolean alarm, List<Guard> guards, int golems,
                            List<VillageBook.Count> threats, VillageBook.Lately lately, MarketOffer.Anchor anchor,
                            List<Recruit> recruits)
        implements CustomPacketPayload {

    /**
     * One of the garrison.
     *
     * @param entity   the entity id, {@code -1} when not loaded
     * @param name     the census name
     * @param office   the persona ({@code citymustgrow:archer}, {@code citymustgrow:troop/desert/spearman})
     * @param lent     whether lent by a neighbour
     * @param order    what they were told last ({@code post}, {@code round}, {@code intercept},
     *                 {@code muster}, {@code escort}, {@code hold_rally}, {@code rest}); empty for none
     * @param weapon   the item in hand, empty for none
     * @param armor    armor points
     * @param health   health in percent
     * @param tier     their troop's tier (decision arvores-de-tropas), {@code 0} if they are of no troop
     * @param xp       their experience towards the next troop
     * @param next     the experience the next troop asks for, {@code 0} at the top of their line
     * @param branches the troops they may become next (persona ids)
     * @param chosen   the branch the player chose for them, empty: the village chooses
     * @param face     their face, as they look in the world; none for a golem
     * @param gear     what they wear and ride, to show them whole when their body is not loaded
     */
    public record Guard(int entity, String name, String office, boolean lent, String order, String weapon, int armor,
                        int health, int tier, int xp, int next, List<String> branches, String chosen, Face face, Gear gear) {

        static final StreamCodec<FriendlyByteBuf, Guard> CODEC = StreamCodec.of(
                (buffer, guard) -> {
                    buffer.writeVarInt(guard.entity());
                    buffer.writeUtf(guard.name(), Wire.MAX_STRING);
                    buffer.writeUtf(guard.office(), Wire.MAX_STRING);
                    buffer.writeBoolean(guard.lent());
                    buffer.writeUtf(guard.order(), Wire.MAX_STRING);
                    buffer.writeUtf(guard.weapon(), Wire.MAX_STRING);
                    buffer.writeVarInt(guard.armor());
                    buffer.writeVarInt(guard.health());
                    buffer.writeVarInt(guard.tier());
                    buffer.writeVarInt(guard.xp());
                    buffer.writeVarInt(guard.next());
                    Wire.writeList(buffer, guard.branches(), Wire.STRING);
                    buffer.writeUtf(guard.chosen(), Wire.MAX_STRING);
                    Face.CODEC.encode(buffer, guard.face());
                    Gear.CODEC.encode(buffer, guard.gear());
                },
                buffer -> new Guard(buffer.readVarInt(), Wire.readString(buffer), Wire.readString(buffer), buffer.readBoolean(),
                        Wire.readString(buffer), Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), Wire.readList(buffer, Wire.STRING),
                        Wire.readString(buffer), Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer)));

        public Guard {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(office, "office");
            Objects.requireNonNull(order, "order");
            Objects.requireNonNull(weapon, "weapon");
            Objects.requireNonNull(chosen, "chosen");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
            branches = List.copyOf(branches);
        }

        /** One whose gear is not told. */
        public Guard(int entity, String name, String office, boolean lent, String order, String weapon, int armor,
                     int health, int tier, int xp, int next, List<String> branches, String chosen, Face face) {
            this(entity, name, office, lent, order, weapon, armor, health, tier, xp, next, branches, chosen, face, Gear.NONE);
        }

        /** One with no face to draw. */
        public Guard(int entity, String name, String office, boolean lent, String order, String weapon, int armor,
                     int health, int tier, int xp, int next, List<String> branches, String chosen) {
            this(entity, name, office, lent, order, weapon, armor, health, tier, xp, next, branches, chosen, Face.NONE);
        }

        /** One of no troop (a golem's place, an old persona the trees do not know). */
        public Guard(int entity, String name, String office, boolean lent, String order, String weapon, int armor,
                     int health) {
            this(entity, name, office, lent, order, weapon, armor, health, 0, 0, 0, List.of(), "");
        }

        /** The same guard with {@code shown} for a face. */
        public Guard withFace(Face shown) {
            return new Guard(entity, name, office, lent, order, weapon, armor, health, tier, xp, next, branches, chosen, shown, gear);
        }

        /** The same guard wearing and riding {@code worn}. */
        public Guard withGear(Gear worn) {
            return new Guard(entity, name, office, lent, order, weapon, armor, health, tier, xp, next, branches, chosen, face, worn);
        }

        public boolean loaded() {
            return entity >= 0;
        }

        /** Whether they have the experience for their next troop (the village upgrades them when it can pay). */
        public boolean ready() {
            return next > 0 && xp >= next;
        }
    }

    /**
     * One the village could hire outright for emeralds, paid by the player ({@link GarrisonHire}):
     * a cheap recruit, a dearer archer, the dearest heavy guard.
     *
     * @param archetype the persona id this would hire ({@code citymustgrow:guard}, {@code citymustgrow:archer}...)
     * @param price     the emeralds it costs, out of the player's own purse
     */
    public record Recruit(String archetype, long price) {

        static final StreamCodec<FriendlyByteBuf, Recruit> CODEC = StreamCodec.of(
                (buffer, recruit) -> {
                    buffer.writeUtf(recruit.archetype(), Wire.MAX_STRING);
                    buffer.writeVarLong(recruit.price());
                },
                buffer -> new Recruit(Wire.readString(buffer), buffer.readVarLong()));

        public Recruit {
            Objects.requireNonNull(archetype, "archetype");
        }
    }

    public static final Type<GarrisonPanel> TYPE = new Type<>(ProtocolVersion.channel("garrison_panel"));

    public static final StreamCodec<FriendlyByteBuf, GarrisonPanel> CODEC = StreamCodec.of(
            (buffer, panel) -> {
                buffer.writeUtf(panel.village(), Wire.MAX_STRING);
                buffer.writeVarInt(panel.cap());
                buffer.writeVarInt(panel.population());
                buffer.writeBoolean(panel.alarm());
                Wire.writeList(buffer, panel.guards(), Guard.CODEC);
                buffer.writeVarInt(panel.golems());
                Wire.writeList(buffer, panel.threats(), VillageBook.Count.CODEC);
                VillageBook.Lately.CODEC.encode(buffer, panel.lately());
                MarketOffer.Anchor.CODEC.encode(buffer, panel.anchor());
                Wire.writeList(buffer, panel.recruits(), Recruit.CODEC);
            },
            buffer -> new GarrisonPanel(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                    Wire.readList(buffer, Guard.CODEC), buffer.readVarInt(), Wire.readList(buffer, VillageBook.Count.CODEC),
                    VillageBook.Lately.CODEC.decode(buffer), MarketOffer.Anchor.CODEC.decode(buffer),
                    Wire.readList(buffer, Recruit.CODEC)));

    /** One without anyone the player may hire outright: the plain census, no strategist's table wired to it. */
    public GarrisonPanel(String village, int cap, int population, boolean alarm, List<Guard> guards, int golems,
                         List<VillageBook.Count> threats, VillageBook.Lately lately, MarketOffer.Anchor anchor) {
        this(village, cap, population, alarm, guards, golems, threats, lately, anchor, List.of());
    }

    public GarrisonPanel {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(lately, "lately");
        Objects.requireNonNull(anchor, "anchor");
        guards = List.copyOf(guards);
        threats = List.copyOf(threats);
        recruits = List.copyOf(recruits);
    }

    /** Those of its own serving, lent ones not counted. */
    public long serving() {
        return guards.stream().filter(guard -> !guard.lent()).count();
    }

    /** Readiness in percent: how full the garrison is, weighed by the health of those in it. */
    public int readiness() {
        if (cap <= 0) {
            return 0;
        }
        long health = guards.stream().filter(guard -> !guard.lent()).mapToLong(Guard::health).sum();
        return (int) Math.min(100, health / cap);
    }

    @Override
    public Type<GarrisonPanel> type() {
        return TYPE;
    }
}
