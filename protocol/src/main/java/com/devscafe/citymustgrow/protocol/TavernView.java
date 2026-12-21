package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a village's tavern as its keeper shows it (decision tavernas-e-mercenarios §8):
 * this week's mercenary bands for hire and the companions sitting there, each with what they look
 * like and wear (to show them whole), what they cost and whether this player may take them now; and
 * the player's purse, terms and retinue. Ids and keys only; the client words them.
 *
 * @param village      the village's name
 * @param tavern       the village's id, as text: what a hire names
 * @param anchor       where the keeper is: the screen closes when the player walks away
 * @param purse        the emeralds the player carries
 * @param hireDiscount percent off the price of a hire (Trade)
 * @param wageDiscount percent off the wages (Leadership)
 * @param retinue      how many follow the player now
 * @param cap          how many may
 * @param dailyWages   what the retinue is paid each day
 * @param daysLeft     the days until the bands change
 */
public record TavernView(String village, String tavern, MarketOffer.Anchor anchor, int purse, int hireDiscount, int wageDiscount,
                         int retinue, int cap, int dailyWages, int daysLeft, List<Band> bands, List<Hero> companions)
        implements CustomPacketPayload {

    /** Why a hire may not be had now: {@code OK} if it may (the names of {@code core.tavern.Hiring.Verdict}). */
    public enum Verdict { OK, GONE, TAKEN, WITH_YOU, LEVEL, FULL, DISLIKES, PURSE }

    /**
     * A band of mercenaries: how many of which troop, of what tier, the price of the whole band and
     * the wage of each man, as one of them looks.
     */
    public record Band(int index, String troop, int tier, int count, int price, int wage, Face face, Gear gear,
                       Verdict verdict) {

        static final StreamCodec<FriendlyByteBuf, Band> CODEC = StreamCodec.of(
                (buffer, band) -> {
                    buffer.writeVarInt(band.index());
                    buffer.writeUtf(band.troop(), Wire.MAX_STRING);
                    buffer.writeVarInt(band.tier());
                    buffer.writeVarInt(band.count());
                    buffer.writeVarInt(band.price());
                    buffer.writeVarInt(band.wage());
                    Face.CODEC.encode(buffer, band.face());
                    Gear.CODEC.encode(buffer, band.gear());
                    buffer.writeVarInt(band.verdict().ordinal());
                },
                buffer -> new Band(buffer.readVarInt(), Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer),
                        PlayerSheetView.readEnum(buffer, Verdict.values())));

        public Band {
            Objects.requireNonNull(troop, "troop");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
            Objects.requireNonNull(verdict, "verdict");
        }
    }

    /** One of a companion's skills and its level. */
    public record Skill(String skill, int level) {

        static final StreamCodec<FriendlyByteBuf, Skill> CODEC = StreamCodec.of(
                (buffer, skill) -> {
                    buffer.writeUtf(skill.skill(), Wire.MAX_STRING);
                    buffer.writeVarInt(skill.level());
                },
                buffer -> new Skill(Wire.readString(buffer), buffer.readVarInt()));

        public Skill {
            Objects.requireNonNull(skill, "skill");
        }
    }

    /**
     * A companion sitting in the tavern: their name, culture and troop, their face and kit, how many
     * lines their story has ({@code citymustgrow.companion.<id>.story.<n>}), their skills, ways, price,
     * wage and the main level they ask, whom of the others they like and dislike (names), and whether
     * this player may take them on now.
     */
    public record Hero(String id, String name, String culture, String troop, Face face, Gear gear, int story, List<Skill> skills,
                       List<String> traits, int price, int wage, int minLevel, List<String> likes, List<String> dislikes,
                       Verdict verdict) {

        static final StreamCodec<FriendlyByteBuf, Hero> CODEC = StreamCodec.of(
                (buffer, hero) -> {
                    buffer.writeUtf(hero.id(), Wire.MAX_STRING);
                    buffer.writeUtf(hero.name(), Wire.MAX_STRING);
                    buffer.writeUtf(hero.culture(), Wire.MAX_STRING);
                    buffer.writeUtf(hero.troop(), Wire.MAX_STRING);
                    Face.CODEC.encode(buffer, hero.face());
                    Gear.CODEC.encode(buffer, hero.gear());
                    buffer.writeVarInt(hero.story());
                    Wire.writeList(buffer, hero.skills(), Skill.CODEC);
                    Wire.writeList(buffer, hero.traits(), Wire.STRING);
                    buffer.writeVarInt(hero.price());
                    buffer.writeVarInt(hero.wage());
                    buffer.writeVarInt(hero.minLevel());
                    Wire.writeList(buffer, hero.likes(), Wire.STRING);
                    Wire.writeList(buffer, hero.dislikes(), Wire.STRING);
                    buffer.writeVarInt(hero.verdict().ordinal());
                },
                buffer -> new Hero(Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer),
                        Wire.readString(buffer), Face.CODEC.decode(buffer), Gear.CODEC.decode(buffer), buffer.readVarInt(),
                        Wire.readList(buffer, Skill.CODEC), Wire.readList(buffer, Wire.STRING), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), Wire.readList(buffer, Wire.STRING),
                        Wire.readList(buffer, Wire.STRING), PlayerSheetView.readEnum(buffer, Verdict.values())));

        public Hero {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(culture, "culture");
            Objects.requireNonNull(troop, "troop");
            Objects.requireNonNull(face, "face");
            Objects.requireNonNull(gear, "gear");
            Objects.requireNonNull(verdict, "verdict");
            skills = List.copyOf(skills);
            traits = List.copyOf(traits);
            likes = List.copyOf(likes);
            dislikes = List.copyOf(dislikes);
        }
    }

    public static final Type<TavernView> TYPE = new Type<>(ProtocolVersion.channel("tavern_view"));

    public static final StreamCodec<FriendlyByteBuf, TavernView> CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeUtf(view.village(), Wire.MAX_STRING);
                buffer.writeUtf(view.tavern(), Wire.MAX_STRING);
                MarketOffer.Anchor.CODEC.encode(buffer, view.anchor());
                buffer.writeVarInt(view.purse());
                buffer.writeVarInt(view.hireDiscount());
                buffer.writeVarInt(view.wageDiscount());
                buffer.writeVarInt(view.retinue());
                buffer.writeVarInt(view.cap());
                buffer.writeVarInt(view.dailyWages());
                buffer.writeVarInt(view.daysLeft());
                Wire.writeList(buffer, view.bands(), Band.CODEC);
                Wire.writeList(buffer, view.companions(), Hero.CODEC);
            },
            buffer -> new TavernView(Wire.readString(buffer), Wire.readString(buffer), MarketOffer.Anchor.CODEC.decode(buffer),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), Wire.readList(buffer, Band.CODEC), Wire.readList(buffer, Hero.CODEC)));

    public TavernView {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(tavern, "tavern");
        Objects.requireNonNull(anchor, "anchor");
        bands = List.copyOf(bands);
        companions = List.copyOf(companions);
    }

    @Override
    public Type<TavernView> type() {
        return TYPE;
    }
}
