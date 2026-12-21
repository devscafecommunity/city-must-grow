package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MiningTest {

    private static final ResourceId STONE = ResourceId.parse("cobblestone");

    /** Solid stone below y 64, air above; water and caves where told. */
    private static final class Rock implements Underground {
        final Set<Position> dug = new HashSet<>();
        final Set<Position> water = new HashSet<>();
        final Set<Position> caves = new HashSet<>();
        final List<Position> torches = new ArrayList<>();
        Optional<Position> entrance = Optional.of(new Position(20, 64, 0));

        @Override
        public Kind kind(Position block) {
            if (water.contains(block)) {
                return Kind.BLOCKED;
            }
            return block.y() >= 64 || dug.contains(block) || caves.contains(block) ? Kind.OPEN : Kind.MINABLE;
        }

        @Override
        public boolean dangerBeside(Position block, Set<Position> mine) {
            return neighbours(block).stream().anyMatch(beside -> water.contains(beside)
                    || caves.contains(beside) && !mine.contains(beside));
        }

        @Override
        public Map<ResourceId, Integer> dig(Position block) {
            dug.add(block);
            return Map.of(STONE, 1);
        }

        @Override
        public void light(Position feet) {
            torches.add(feet);
        }

        @Override
        public Optional<Position> entrance(Position center, int minDistance, int radius) {
            return entrance;
        }

        static List<Position> neighbours(Position at) {
            return List.of(new Position(at.x() + 1, at.y(), at.z()), new Position(at.x() - 1, at.y(), at.z()),
                    new Position(at.x(), at.y() + 1, at.z()), new Position(at.x(), at.y() - 1, at.z()),
                    new Position(at.x(), at.y(), at.z() + 1), new Position(at.x(), at.y(), at.z() - 1));
        }
    }

    private static int digAll(Mining mining) {
        int dug = 0;
        for (int i = 0; i < 1_000; i++) {
            var site = mining.worksitesNear(Position.ORIGIN, 32).findFirst();
            if (site.isEmpty()) {
                break;
            }
            dug += site.get().workOnce().getOrDefault(STONE, 0);
        }
        return dug;
    }

    @Test
    void the_mine_is_a_staircase_then_a_gallery_never_a_shaft() {
        var plan = Mining.plan(new Position(0, 64, 0), Mining.Heading.EAST);

        assertThat(plan).hasSize(Mining.DEPTH * 3 + Mining.GALLERY * 2);
        // No column is ever dug deeper than one block below the one before it: always a step.
        for (int i = 1; i < plan.size(); i++) {
            var before = plan.get(i - 1);
            var now = plan.get(i);
            assertThat(now.x() - before.x()).isBetween(0, 1);
        }
        var floors = new ArrayList<Integer>();
        for (int i = 0; i < plan.size(); i++) {
            if (Mining.isFloor(plan, i)) {
                floors.add(plan.get(i).y());
            }
        }
        for (int i = 1; i < floors.size(); i++) {
            assertThat(floors.get(i - 1) - floors.get(i)).isBetween(0, 1);
        }
        assertThat(floors.getLast()).isEqualTo(64 - Mining.DEPTH);
    }

    @Test
    void it_heads_away_from_the_village() {
        assertThat(Mining.outward(Position.ORIGIN, new Position(20, 64, 3))).isEqualTo(Mining.Heading.EAST);
        assertThat(Mining.outward(Position.ORIGIN, new Position(-2, 64, -30))).isEqualTo(Mining.Heading.NORTH);
    }

    @Test
    void the_miner_digs_the_whole_mine_and_lights_it() {
        var rock = new Rock();
        var mining = new Mining(rock, Position.ORIGIN, 48);

        int dug = digAll(mining);

        assertThat(dug).isPositive();
        assertThat(rock.torches).hasSizeGreaterThanOrEqualTo((Mining.DEPTH + Mining.GALLERY) / Mining.LIGHT_EVERY - 1);
        assertThat(rock.torches).allMatch(torch -> rock.dug.contains(torch));
    }

    @Test
    void it_stops_short_of_water_and_caves() {
        var rock = new Rock();
        rock.water.add(new Position(26, 58, 1));
        var mining = new Mining(rock, Position.ORIGIN, 48);
        rock.entrance = Optional.of(new Position(20, 64, 0));

        digAll(mining);

        assertThat(rock.dug).noneMatch(block -> Rock.neighbours(block).contains(new Position(26, 58, 1)));
        assertThat(rock.dug).doesNotContain(new Position(26, 58, 0)).allMatch(block -> block.x() <= 26);

        var caveRock = new Rock();
        caveRock.caves.add(new Position(30, 55, 1));
        digAll(new Mining(caveRock, Position.ORIGIN, 48));
        assertThat(caveRock.dug).noneMatch(block -> Rock.neighbours(block).contains(new Position(30, 55, 1)));
    }

    @Test
    void no_entrance_no_mine() {
        var rock = new Rock();
        rock.entrance = Optional.empty();

        assertThat(new Mining(rock, Position.ORIGIN, 48).worksitesNear(Position.ORIGIN, 32)).isEmpty();
    }

    @Test
    void quotas_follow_the_tier_and_the_people() {
        assertThat(JobQuota.perTrade(1, 0)).isZero();
        assertThat(JobQuota.perTrade(1, 3)).isEqualTo(1);
        assertThat(JobQuota.perTrade(4, 12)).isEqualTo(4);
        assertThat(JobQuota.extraBuilders(true)).isEqualTo(1);
        assertThat(JobQuota.extraBuilders(false)).isZero();
    }

    /**
     * Fixes the walled town bug (dozens of residents, only Miner 6 / Woodcutter 9 / Farmer 14 at
     * work): the tier used to CAP the quota (`min(level, population/6)`), so a young or mid-level
     * village with a big population never drafted more idle hands no matter how many it had. The
     * tier is a floor now, never a ceiling: a big population always outgrows it.
     */
    @Test
    void a_big_population_is_never_capped_by_a_low_tier() {
        assertThat(JobQuota.perTrade(1, 40)).isEqualTo(6);
        assertThat(JobQuota.perTrade(3, 40)).isEqualTo(6);
        assertThat(JobQuota.perTrade(6, 3)).isEqualTo(6);
    }
}
