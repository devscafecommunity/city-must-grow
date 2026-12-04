package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, in answer to a {@link VillageBookRequest}: everything the village book shows.
 * Ids, not text: the client turns them into names in the player's language. Read-only.
 *
 * @param jobs       workers per job id ({@code minecraft:farmer}, {@code citymustgrow:woodcutter})
 * @param stock      the largest stocks, by item id
 * @param needs      building ids the village wants to build, most urgent first
 * @param wanted     materials its next building still lacks, by material ({@code #minecraft:logs} for a tag)
 * @param building   building id under construction, empty if none; {@code progress} percent of it
 * @param neighbours villages it trades with
 */
public record VillageBook(String name, long day, int population, int homes, long treasury, List<Count> jobs,
                          List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                          Defense defense, List<Neighbour> neighbours, int caravans) implements CustomPacketPayload {

    /** An id and how many. */
    public record Count(String id, long amount) {

        static final StreamCodec<FriendlyByteBuf, Count> CODEC = StreamCodec.of(
                (buffer, count) -> {
                    buffer.writeUtf(count.id(), Wire.MAX_STRING);
                    buffer.writeVarLong(count.amount());
                },
                buffer -> new Count(Wire.readString(buffer), buffer.readVarLong()));
    }

    /** How the village defends itself right now. */
    public record Defense(int guards, int borrowed, boolean alarm, int threats, int shelters, boolean townHall) {

        static final StreamCodec<FriendlyByteBuf, Defense> CODEC = StreamCodec.of(
                (buffer, defense) -> {
                    buffer.writeVarInt(defense.guards());
                    buffer.writeVarInt(defense.borrowed());
                    buffer.writeBoolean(defense.alarm());
                    buffer.writeVarInt(defense.threats());
                    buffer.writeVarInt(defense.shelters());
                    buffer.writeBoolean(defense.townHall());
                },
                buffer -> new Defense(buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readBoolean()));
    }

    /** A neighbouring village: how far, how fond of each other, and whether a road joins them. */
    public record Neighbour(String name, int distance, int affinity, boolean road) {

        static final StreamCodec<FriendlyByteBuf, Neighbour> CODEC = StreamCodec.of(
                (buffer, neighbour) -> {
                    buffer.writeUtf(neighbour.name(), Wire.MAX_STRING);
                    buffer.writeVarInt(neighbour.distance());
                    buffer.writeVarInt(neighbour.affinity());
                    buffer.writeBoolean(neighbour.road());
                },
                buffer -> new Neighbour(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readBoolean()));
    }

    public static final Type<VillageBook> TYPE = new Type<>(ProtocolVersion.channel("village_book"));

    private static final StreamCodec<FriendlyByteBuf, String> ID = StreamCodec.of(
            (buffer, id) -> buffer.writeUtf(id, Wire.MAX_STRING), Wire::readString);

    public static final StreamCodec<FriendlyByteBuf, VillageBook> CODEC = StreamCodec.of(
            (buffer, book) -> {
                buffer.writeUtf(book.name(), Wire.MAX_STRING);
                buffer.writeVarLong(book.day());
                buffer.writeVarInt(book.population());
                buffer.writeVarInt(book.homes());
                buffer.writeVarLong(book.treasury());
                Wire.writeList(buffer, book.jobs(), Count.CODEC);
                Wire.writeList(buffer, book.stock(), Count.CODEC);
                Wire.writeList(buffer, book.needs(), ID);
                Wire.writeList(buffer, book.wanted(), Count.CODEC);
                buffer.writeUtf(book.building(), Wire.MAX_STRING);
                buffer.writeVarInt(book.progress());
                Defense.CODEC.encode(buffer, book.defense());
                Wire.writeList(buffer, book.neighbours(), Neighbour.CODEC);
                buffer.writeVarInt(book.caravans());
            },
            buffer -> new VillageBook(Wire.readString(buffer), buffer.readVarLong(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarLong(), Wire.readList(buffer, Count.CODEC),
                    Wire.readList(buffer, Count.CODEC), Wire.readList(buffer, ID), Wire.readList(buffer, Count.CODEC),
                    Wire.readString(buffer), buffer.readVarInt(), Defense.CODEC.decode(buffer),
                    Wire.readList(buffer, Neighbour.CODEC), buffer.readVarInt()));

    public VillageBook {
        jobs = List.copyOf(jobs);
        stock = List.copyOf(stock);
        needs = List.copyOf(needs);
        wanted = List.copyOf(wanted);
        neighbours = List.copyOf(neighbours);
    }

    @Override
    public Type<VillageBook> type() {
        return TYPE;
    }
}
