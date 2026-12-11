package com.devscafe.citymustgrow.common.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class WallsSavedDataTest {

    private static final VillageId VILLAGE = new VillageId(new UUID(0, 1));
    private static final VillageId OTHER = new VillageId(new UUID(0, 2));
    private static final WallsSavedData.Piece TOWER = new WallsSavedData.Piece(
            ResourceId.parse("citymustgrow:generated/wall_tower/v1/7x7/f1b0/oak_stone/s12"), new Position(10, 0, -4), 1, 64);
    private static final WallsSavedData.Piece GATE = new WallsSavedData.Piece(
            ResourceId.parse("citymustgrow:generated/gatehouse/v1/7x15/f1b0/oak_stone/s7"), new Position(40, 0, 0), 3, 63);

    @Test
    void the_columns_and_the_pieces_started_survive_an_nbt_round_trip() {
        var data = new WallsSavedData();
        data.add(VILLAGE, new Position(1, 64, 2));
        data.addPiece(VILLAGE, TOWER);
        data.addPiece(VILLAGE, GATE);
        data.addPiece(OTHER, GATE);

        var reloaded = roundTrip(data);

        assertThat(reloaded.columns(VILLAGE)).containsExactly(new Position(1, 64, 2));
        assertThat(reloaded.pieces(VILLAGE)).containsExactly(TOWER, GATE);
        assertThat(reloaded.pieces(OTHER)).containsExactly(GATE);
    }

    @Test
    void a_piece_taken_down_is_forgotten_and_one_started_twice_is_kept_once() {
        var data = new WallsSavedData();
        data.addPiece(VILLAGE, TOWER);
        data.addPiece(VILLAGE, TOWER);
        data.addPiece(VILLAGE, GATE);

        data.removePiece(VILLAGE, TOWER);

        assertThat(roundTrip(data).pieces(VILLAGE)).containsExactly(GATE);
        assertThat(data.isDirty()).isTrue();
    }

    @Test
    void a_save_from_before_the_pieces_reads_with_none() {
        var column = new CompoundTag();
        column.putString("village", new UUID(0, 1).toString());
        var columns = new ListTag();
        columns.add(position());
        column.put("columns", columns);
        var walls = new ListTag();
        walls.add(column);
        var old = new CompoundTag();
        old.putInt("format", 1);
        old.put("walls", walls);

        var read = WallsSavedData.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();

        assertThat(read.columns(VILLAGE)).hasSize(1);
        assertThat(read.pieces(VILLAGE)).isEmpty();
    }

    private static Tag position() {
        return com.devscafe.citymustgrow.common.persistence.VillageCodecs.POSITION
                .encodeStart(NbtOps.INSTANCE, new Position(3, 70, 4)).getOrThrow();
    }

    private static WallsSavedData roundTrip(WallsSavedData data) {
        Tag tag = WallsSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        return WallsSavedData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
