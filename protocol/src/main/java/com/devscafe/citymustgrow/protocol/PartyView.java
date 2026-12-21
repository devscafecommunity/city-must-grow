package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player's party as the caravan master shows it (decision
 * mestre-da-caravana): every member of their retinue (what they were told, their body if they have
 * one, face and gear for the figure, health, wage, experience, a companion's level, points and
 * skills, a mercenary's promotions) and the prisoners in the caravan (what each fetches here, the
 * chance each joins). Keys and ids only; the client words them.
 *
 * @param enabled     whether the caravan is on in this world (the taverns' switch)
 * @param purse       the emeralds the player carries
 * @param cap         how many people the player's retinue may hold
 * @param dailyWages  what the party is paid each day, the stashed at half
 * @param prisonerCap how many prisoners the player keeps
 * @param ransomHere  whether someone who pays ransoms stands by (a tavern keeper, a captain of the guard)
 * @param members     the retinue, in the order they joined
 * @param prisoners   the prisoners, in the order taken
 * @param donateVillage the name of the village whose land the player stands on, who may donate a
 *                      follower to its garrison, free; empty where no village's land is here
 */
public record PartyView(boolean enabled, int purse, int cap, int dailyWages, int prisonerCap, boolean ransomHere,
                        List<Member> members, List<Captive> prisoners, String donateVillage) implements CustomPacketPayload {

    /** A mercenary or a companion. */
    public enum Kind { MERCENARY, COMPANION }

    /** What a member was told. */
    public enum Stance { FOLLOW, WAIT, STASHED }

    /** A companion's skill: its level and whether a point may raise it now. */
    public record Skill(String skill, int level, boolean raisable) {

        static final StreamCodec<FriendlyByteBuf, Skill> CODEC = StreamCodec.of(
                (buffer, skill) -> {
                    buffer.writeUtf(skill.skill(), Wire.MAX_STRING);
                    buffer.writeVarInt(skill.level());
                    buffer.writeBoolean(skill.raisable());
                },
                buffer -> new Skill(Wire.readString(buffer), buffer.readVarInt(), buffer.readBoolean()));

        public Skill {
            Objects.requireNonNull(skill, "skill");
        }
    }

    /** A troop a mercenary may be promoted to: its tier, what it costs, the wage then, whether they have the experience. */
    public record Upgrade(String troop, int tier, int price, int wage, boolean ready) {

        static final StreamCodec<FriendlyByteBuf, Upgrade> CODEC = StreamCodec.of(
                (buffer, upgrade) -> {
                    buffer.writeUtf(upgrade.troop(), Wire.MAX_STRING);
                    buffer.writeVarInt(upgrade.tier());
                    buffer.writeVarInt(upgrade.price());
                    buffer.writeVarInt(upgrade.wage());
                    buffer.writeBoolean(upgrade.ready());
                },
                buffer -> new Upgrade(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readBoolean()));

        public Upgrade {
            Objects.requireNonNull(troop, "troop");
        }
    }

    /**
     * One of the retinue.
     *
     * @param id        their id in the retinue ({@code m3}, a companion's id)
     * @param kind      a mercenary or a companion
     * @param name      a companion's name; empty for a mercenary (the client words their troop)
     * @param troop     the troop whose kit they wear ({@code citymustgrow:troop/plains/footman})
     * @param stance    what they were told
     * @param entity    their body's network id, {@code -1} for none (stashed, or not yet given)
     * @param face      their face
     * @param gear      what they wear and hold
     * @param health    their body's health in half hearts, {@code -1} for no body
     * @param maxHealth their body's most health, {@code -1} for no body
     * @param wage      what they are paid each day, by what they were told
     * @param xp        their experience
     * @param xpNext    the experience their next level (a companion) or promotion (a mercenary) asks; 0 for none
     * @param level     a companion's level; a mercenary's troop tier
     * @param points    a companion's points to spend
     * @param skills    a companion's skills
     * @param upgrades  the troops a mercenary may become
     */
    public record Member(String id, Kind kind, String name, String troop, Stance stance, int entity, Face face, Gear gear, int health,
                         int maxHealth, int wage, long xp, long xpNext, int level, int points, List<Skill> skills,
                         List<Upgrade> upgrades) {

        static final StreamCodec<FriendlyByteBuf, Member> CODEC = StreamCodec.of(
                (buffer, member) -> {
                    buffer.writeUtf(member.id(), Wire.MAX_STRING);
                    buffer.writeVarInt(member.kind().ordinal());
                    buffer.writeUtf(member.name(), Wire.MAX_STRING);
                    buffer.writeUtf(member.troop(), Wire.MAX_STRING);
                    buffer.writeVarInt(member.stance().ordinal());
                    buffer.writeInt(member.entity());
                    Face.CODEC.encode(buffer, member.face());
                    Gear.CODEC.encode(buffer, member.gear());
                    buffer.writeInt(member.health());
                    buffer.writeInt(member.maxHealth());
                    buffer.writeVarInt(member.wage());
                    buffer.writeVarLong(member.xp());
                    buffer.writeVarLong(member.xpNext());
                    buffer.writeVarInt(member.level());
                    buffer.writeVarInt(member.points());
                    Wire.writeList(buffer, member.skills(), Skill.CODEC);
                    Wire.writeList(buffer, member.upgrades(), Upgrade.CODEC);
                },
                buffer -> new Member(Wire.readString(buffer), PlayerSheetView.readEnum(buffer, Kind.values()), Wire.readString(buffer),
                        Wire.readString(buffer), PlayerSheetView.readEnum(buffer, Stance.values()), buffer.readInt(),
                        Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer), buffer.readInt(), buffer.readInt(), buffer.readVarInt(),
                        buffer.readVarLong(), buffer.readVarLong(), buffer.readVarInt(), buffer.readVarInt(),
                        Wire.readList(buffer, Skill.CODEC), Wire.readList(buffer, Upgrade.CODEC)));

        public Member {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(troop, "troop");
            Objects.requireNonNull(stance, "stance");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
            skills = List.copyOf(skills);
            upgrades = List.copyOf(upgrades);
        }
    }

    /**
     * A prisoner in the caravan.
     *
     * @param id            their id in the party ({@code p2})
     * @param persona       the bandit's persona ({@code citymustgrow:bandit/looter})
     * @param tier          their troop's tier
     * @param days          days held
     * @param ransom        what they fetch, in emeralds
     * @param recruitChance their chance to join if asked today, in percent
     * @param askedToday    whether they were asked today already
     * @param face          their face
     * @param gear          what they wear
     */
    public record Captive(String id, String persona, int tier, long days, int ransom, int recruitChance, boolean askedToday,
                          Face face, Gear gear) {

        static final StreamCodec<FriendlyByteBuf, Captive> CODEC = StreamCodec.of(
                (buffer, captive) -> {
                    buffer.writeUtf(captive.id(), Wire.MAX_STRING);
                    buffer.writeUtf(captive.persona(), Wire.MAX_STRING);
                    buffer.writeVarInt(captive.tier());
                    buffer.writeVarLong(captive.days());
                    buffer.writeVarInt(captive.ransom());
                    buffer.writeVarInt(captive.recruitChance());
                    buffer.writeBoolean(captive.askedToday());
                    Face.CODEC.encode(buffer, captive.face());
                    Gear.CODEC.encode(buffer, captive.gear());
                },
                buffer -> new Captive(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarInt(), buffer.readVarLong(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(), Face.CODEC.decode(buffer),
                        Gear.CODEC.decode(buffer)));

        public Captive {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(persona, "persona");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
        }
    }

    public static final Type<PartyView> TYPE = new Type<>(ProtocolVersion.channel("party_view"));

    public static final StreamCodec<FriendlyByteBuf, PartyView> CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBoolean(view.enabled());
                buffer.writeVarInt(view.purse());
                buffer.writeVarInt(view.cap());
                buffer.writeVarInt(view.dailyWages());
                buffer.writeVarInt(view.prisonerCap());
                buffer.writeBoolean(view.ransomHere());
                Wire.writeList(buffer, view.members(), Member.CODEC);
                Wire.writeList(buffer, view.prisoners(), Captive.CODEC);
                buffer.writeUtf(view.donateVillage(), Wire.MAX_STRING);
            },
            buffer -> new PartyView(buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readBoolean(), Wire.readList(buffer, Member.CODEC), Wire.readList(buffer, Captive.CODEC),
                    Wire.readString(buffer)));

    public PartyView {
        members = List.copyOf(members);
        prisoners = List.copyOf(prisoners);
        Objects.requireNonNull(donateVillage, "donateVillage");
    }

    /** Whether a follower may be donated to a village's garrison right now (the player stands on one's land). */
    public boolean canDonate() {
        return !donateVillage.isEmpty();
    }

    /** The member {@code id}, if they are of the party. */
    public java.util.Optional<Member> member(String id) {
        return members.stream().filter(member -> member.id().equals(id)).findFirst();
    }

    @Override
    public Type<PartyView> type() {
        return TYPE;
    }
}
