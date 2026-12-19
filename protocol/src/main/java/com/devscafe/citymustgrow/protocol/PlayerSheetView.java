package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player's character sheet as the identity tag shows it (decision
 * ficha-do-jogador §7): the main level, each skill's level and progress, every perk and where the
 * player stands with it, the statistics and the journal of missions. Ids and keys only; the client
 * words them.
 *
 * @param enabled      whether the system runs (off: the sheet is shown, nothing is learned)
 * @param mainProgress how far towards the next main level, in thousandths
 * @param points       perk points left over all skills
 */
public record PlayerSheetView(String name, boolean enabled, int mainLevel, int mainProgress, int points, List<SkillLine> skills,
                              List<PerkLine> perks, List<Stat> stats, List<QuestView> quests) implements CustomPacketPayload {

    /** Where the player stands with a perk. */
    public enum State { TAKEN, OPEN, LOCKED, EXCLUDED }

    /** How a bonus reads. */
    public enum Unit { PERCENT, POINTS, BASIS_POINTS }

    /** A skill: its level, the experience into the level under way and what that level asks (0 at the top), and its points left. */
    public record SkillLine(String skill, int level, long xp, long into, long span, int points) {

        static final StreamCodec<FriendlyByteBuf, SkillLine> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeUtf(line.skill(), Wire.MAX_STRING);
                    buffer.writeVarInt(line.level());
                    buffer.writeVarLong(line.xp());
                    buffer.writeVarLong(line.into());
                    buffer.writeVarLong(line.span());
                    buffer.writeVarInt(line.points());
                },
                buffer -> new SkillLine(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong(), buffer.readVarInt()));

        public SkillLine {
            Objects.requireNonNull(skill, "skill");
        }
    }

    /** What a perk gives: {@code value} of an effect, read in {@code unit}. */
    public record Bonus(String effect, Unit unit, int value) {

        static final StreamCodec<FriendlyByteBuf, Bonus> CODEC = StreamCodec.of(
                (buffer, bonus) -> {
                    buffer.writeUtf(bonus.effect(), Wire.MAX_STRING);
                    buffer.writeVarInt(bonus.unit().ordinal());
                    buffer.writeVarInt(bonus.value());
                },
                buffer -> new Bonus(Wire.readString(buffer), readEnum(buffer, Unit.values()), buffer.readVarInt()));

        public Bonus {
            Objects.requireNonNull(effect, "effect");
            Objects.requireNonNull(unit, "unit");
        }
    }

    /** A perk: its skill and tier, the skill and main levels it asks for, the player's standing with it, and what it gives. */
    public record PerkLine(String id, String skill, int tier, int skillLevel, int mainLevel, State state, List<Bonus> bonuses) {

        static final StreamCodec<FriendlyByteBuf, PerkLine> CODEC = StreamCodec.of(
                (buffer, perk) -> {
                    buffer.writeUtf(perk.id(), Wire.MAX_STRING);
                    buffer.writeUtf(perk.skill(), Wire.MAX_STRING);
                    buffer.writeVarInt(perk.tier());
                    buffer.writeVarInt(perk.skillLevel());
                    buffer.writeVarInt(perk.mainLevel());
                    buffer.writeVarInt(perk.state().ordinal());
                    Wire.writeList(buffer, perk.bonuses(), Bonus.CODEC);
                },
                buffer -> new PerkLine(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), readEnum(buffer, State.values()), Wire.readList(buffer, Bonus.CODEC)));

        public PerkLine {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(skill, "skill");
            Objects.requireNonNull(state, "state");
            bonuses = List.copyOf(bonuses);
        }
    }

    /** A number of the statistics tab. */
    public record Stat(String key, long value) {

        static final StreamCodec<FriendlyByteBuf, Stat> CODEC = StreamCodec.of(
                (buffer, stat) -> {
                    buffer.writeUtf(stat.key(), Wire.MAX_STRING);
                    buffer.writeVarLong(stat.value());
                },
                buffer -> new Stat(Wire.readString(buffer), buffer.readVarLong()));

        public Stat {
            Objects.requireNonNull(key, "key");
        }
    }

    public static final Type<PlayerSheetView> TYPE = new Type<>(ProtocolVersion.channel("player_sheet"));

    public static final StreamCodec<FriendlyByteBuf, PlayerSheetView> CODEC = StreamCodec.of(
            (buffer, sheet) -> {
                buffer.writeUtf(sheet.name(), Wire.MAX_STRING);
                buffer.writeBoolean(sheet.enabled());
                buffer.writeVarInt(sheet.mainLevel());
                buffer.writeVarInt(sheet.mainProgress());
                buffer.writeVarInt(sheet.points());
                Wire.writeList(buffer, sheet.skills(), SkillLine.CODEC);
                Wire.writeList(buffer, sheet.perks(), PerkLine.CODEC);
                Wire.writeList(buffer, sheet.stats(), Stat.CODEC);
                Wire.writeList(buffer, sheet.quests(), QuestView.CODEC);
            },
            buffer -> new PlayerSheetView(Wire.readString(buffer), buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), Wire.readList(buffer, SkillLine.CODEC), Wire.readList(buffer, PerkLine.CODEC),
                    Wire.readList(buffer, Stat.CODEC), Wire.readList(buffer, QuestView.CODEC)));

    public PlayerSheetView {
        Objects.requireNonNull(name, "name");
        skills = List.copyOf(skills);
        perks = List.copyOf(perks);
        stats = List.copyOf(stats);
        quests = List.copyOf(quests);
    }

    /** One of {@code values} by its ordinal; a bad one is refused. */
    static <E extends Enum<E>> E readEnum(FriendlyByteBuf buffer, E[] values) {
        int ordinal = buffer.readVarInt();
        if (ordinal < 0 || ordinal >= values.length) {
            throw new IllegalArgumentException("no such value on the wire: " + ordinal);
        }
        return values[ordinal];
    }

    @Override
    public Type<PlayerSheetView> type() {
        return TYPE;
    }
}
